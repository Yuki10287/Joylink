package com.joylink.notification;

import jakarta.validation.constraints.Email;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties("joylink.mail")
@Validated
public record MailProperties(@Email String from) {
}
