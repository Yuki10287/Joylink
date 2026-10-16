package com.joylink.notification;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties("joylink.mail")
public class MailApiProperties {
    private String apiBase = "";
    private String apiKey = "";
    @DurationMin(millis = 1)
    private Duration connectTimeout = Duration.ofSeconds(3);
    @DurationMin(millis = 1)
    private Duration readTimeout = Duration.ofSeconds(10);
}
