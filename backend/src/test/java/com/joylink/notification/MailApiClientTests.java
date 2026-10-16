package com.joylink.notification;

import static org.assertj.core.api.Assertions.*;

import com.joylink.notification.enums.MailAttemptState;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MailApiClientTests {
    private final LocalMailApiServer server = new LocalMailApiServer();
    @AfterEach void close() { server.close(); }

    @ParameterizedTest
    @CsvSource({"queued,QUEUED", "submitted,SUBMITTED", "failed,FAILED", "cancelled,CANCELLED", "unknown,UNKNOWN"})
    void mapsOnlyDocumentedPlatformStates(String status, MailAttemptState expected) {
        server.enqueue(202, "{\"id\":\"opaque-42\",\"status\":\"" + status + "\",\"provider_id\":\"not-the-id\"}");
        var result = submit(client());
        assertThat(result.state()).isEqualTo(expected);
        assertThat(result.messageId()).isEqualTo("opaque-42");
        assertThat(server.requests()).singleElement().satisfies(request -> {
            assertThat(request.path()).isEqualTo("/api/mail/send");
            assertThat(request.authorization()).isEqualTo("Bearer local-test-key");
            assertThat(UUID.fromString(request.requestKey())).isNotNull();
            assertThat(request.body().fieldNames()).toIterable().containsExactlyInAnyOrder("to", "subject", "text");
            assertThat(request.body().path("to").asText()).isEqualTo("customer@example.invalid");
        });
    }

    @ParameterizedTest
    @CsvSource({"401,invalid_api_key,true", "400,idempotency_key_required,true", "422,invalid_email,true",
            "429,rate_limited,true", "429,daily_quota_exceeded,true", "429,monthly_quota_exceeded,true",
            "409,idempotency_conflict,false", "503,mail_unavailable,false", "500,unexpected_error,false"})
    void classifiesRejectionWithoutExposingRawResponse(int status, String code, boolean rejected) {
        server.enqueue(status, "{\"error_code\":\"" + code + "\",\"error\":\"private-key-and-recipient\"}");
        var result = submit(client());
        assertThat(result.state()).isNull();
        assertThat(result.rejected()).isEqualTo(rejected);
        assertThat(result.failureReason()).doesNotContain("private-key-and-recipient");
        assertThat(result.httpStatus()).isEqualTo(status);
        if (!code.equals("invalid_email") && !code.equals("unexpected_error")) {
            assertThat(result.failureReason()).contains(code);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"id\":\"x\",\"status\":\"delivered\"}", "{\"status\":\"queued\"}", "not-json"})
    void unexpectedResponseDoesNotInventSuccessOrKnownFailure(String body) {
        server.enqueue(202, body);
        var result = submit(client());
        assertThat(result.hasMailState()).isFalse();
        assertThat(result.rejected()).isFalse();
        assertThat(server.requests()).hasSize(1);
    }

    @Test void missingConfigurationFailsBeforeHttpCall() {
        assertThatThrownBy(() -> submit(new MailApiClient(new MailApiProperties())))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
        assertThat(server.requests()).isEmpty();
    }

    @Test void queryUsesOpaqueMessageIdAndNeverAddsAnIdempotencyKey() {
        var result = client().query("a b?c#d");
        assertThat(result.hasMailState()).isTrue();
        assertThat(server.requests()).singleElement().satisfies(request -> {
            assertThat(request.method()).isEqualTo("GET");
            assertThat(request.path()).isEqualTo("/api/mail/messages/a%20b%3Fc%23d");
            assertThat(request.requestKey()).isNull();
        });
    }

    @Test void queryDoesNotAcceptTheStateOfAnotherMessage() {
        server.enqueue(200, "{\"id\":\"different-id\",\"status\":\"submitted\"}");
        var result = client().query("original-id");
        assertThat(result.hasMailState()).isFalse();
        assertThat(result.failureReason()).contains("编号与原请求不一致");
    }

    private MailApiClient client() {
        var properties = new MailApiProperties();
        properties.setApiBase(server.baseUrl());
        properties.setApiKey("local-test-key");
        properties.setReadTimeout(Duration.ofSeconds(2));
        return new MailApiClient(properties);
    }

    private MailApiClient.Result submit(MailApiClient client) {
        return client.submit(UUID.randomUUID().toString(), "customer@example.invalid", "发货确认", "模拟单号 S-1");
    }
}
