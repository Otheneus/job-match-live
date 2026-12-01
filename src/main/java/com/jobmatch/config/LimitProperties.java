package com.jobmatch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Caps that keep a public deploy from burning the LLM budget. 0 or less means no limit. */
@ConfigurationProperties("app.limits")
public record LimitProperties(int userDaily, int userPerMinute, int globalDaily,
                              int signupsPerIpHourly, int failedLoginsPerIpHourly) {}
