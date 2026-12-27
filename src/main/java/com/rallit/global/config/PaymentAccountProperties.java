package com.rallit.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("rallit.payment.account")
public record PaymentAccountProperties(String bankName, String accountNumber, String accountHolder) {
}
