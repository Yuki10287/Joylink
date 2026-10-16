package com.joylink.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.joylink.notification.enums.MailAttemptState;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import java.net.http.HttpClient;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** 指定邮件平台的 HTTP 契约；不自动重试，也不输出请求及原始错误响应。 */
@Component
public class MailApiClient {
    private final RestClient client;
    private final boolean configured;

    public MailApiClient(MailApiProperties properties) {
        configured = StringUtils.hasText(properties.getApiBase()) && StringUtils.hasText(properties.getApiKey());
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(properties.getConnectTimeout()).build());
        factory.setReadTimeout(properties.getReadTimeout());
        client = RestClient.builder().baseUrl(properties.getApiBase())
                .defaultHeaders(headers -> headers.setBearerAuth(properties.getApiKey()))
                .requestFactory(factory).build();
    }

    public Result submit(String requestKey, String recipientEmail, String subject, String body) {
        requireConfiguration();
        try {
            return client.post().uri("/mail/send").header("Idempotency-Key", requestKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new MailBody(recipientEmail, subject, body))
                    .exchange((request, response) -> parse(response.getStatusCode().value(),
                            response.bodyTo(JsonNode.class)));
        } catch (RestClientException exception) {
            return new Result(null, null, "邮件 API 通信失败或响应无法识别，需核实原请求", false, null);
        }
    }

    public Result query(String messageId) {
        requireConfiguration();
        try {
            var result = client.get().uri("/mail/messages/{id}", messageId)
                    .exchange((request, response) -> parse(response.getStatusCode().value(),
                            response.bodyTo(JsonNode.class)));
            if (result.hasMailState() && !messageId.equals(result.messageId())) {
                return new Result(null, null, "邮件 API 返回的邮件编号与原请求不一致，需核实原请求", false, result.httpStatus());
            }
            return result;
        } catch (RestClientException exception) {
            return new Result(null, null, "邮件 API 查询失败或响应无法识别，请稍后核实", false, null);
        }
    }

    private void requireConfiguration() {
        if (!configured) throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "订单已发货；邮件 API 尚未配置，通知等待管理员核实");
    }

    private Result parse(int status, JsonNode body) {
        if (status >= 200 && status < 300 && body != null) {
            String id = body.path("id").isTextual() ? body.path("id").asText() : null;
            MailAttemptState state = switch (body.path("status").asText()) {
                case "queued" -> MailAttemptState.QUEUED;
                case "submitted" -> MailAttemptState.SUBMITTED;
                case "failed" -> MailAttemptState.FAILED;
                case "cancelled" -> MailAttemptState.CANCELLED;
                case "unknown" -> MailAttemptState.UNKNOWN;
                default -> null;
            };
            if (StringUtils.hasText(id) && state != null) {
                String reason = switch (state) {
                    case FAILED -> errorReason(body.path("error_code").asText(), "平台报告邮件发送失败");
                    case CANCELLED -> "邮件已被平台取消";
                    case UNKNOWN -> "平台尚不能确定邮件结果，需核实原请求";
                    default -> null;
                };
                return new Result(state, id, reason, false, status);
            }
        }
        String reason = errorReason(body == null ? "" : body.path("error_code").asText(),
                "邮件 API 返回 HTTP " + status + "，未取得有效邮件结果");
        // 这些状态在接入契约中明确表示未受理；409 和 503 不具有该保证。
        boolean rejected = status == 400 || status == 401 || status == 422 || status == 429;
        return new Result(null, null, reason, rejected, status);
    }

    private String errorReason(String code, String fallback) {
        return switch (code) {
            case "invalid_api_key" -> "邮件 API 密钥无效（invalid_api_key）";
            case "idempotency_key_required" -> "邮件 API 缺少请求标识（idempotency_key_required）";
            case "idempotency_conflict" -> "邮件请求标识与原内容冲突，需核实原请求（idempotency_conflict）";
            case "rate_limited" -> "邮件 API 请求受限（rate_limited）";
            case "daily_quota_exceeded" -> "邮件 API 当日额度不足（daily_quota_exceeded）";
            case "monthly_quota_exceeded" -> "邮件 API 当月额度不足（monthly_quota_exceeded）";
            case "mail_unavailable" -> "邮件 API 暂不可用，是否受理尚不明确（mail_unavailable）";
            default -> fallback;
        };
    }

    private record MailBody(String to, String subject, String text) {}

    public record Result(MailAttemptState state, String messageId, String failureReason,
                         boolean rejected, Integer httpStatus) {
        public boolean hasMailState() { return state != null; }
    }
}
