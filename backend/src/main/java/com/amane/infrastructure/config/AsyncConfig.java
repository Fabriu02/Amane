package com.amane.infrastructure.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Enables asynchronous event processing for decoupled email dispatch (RN-019, architect.md §6.4).
 */
@Configuration
@EnableAsync(proxyTargetClass = true)
public class AsyncConfig {
}
