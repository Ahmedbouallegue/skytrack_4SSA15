package com.skytrack.apigateway.loadbalancer;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.context.annotation.Configuration;

/**
 * Partie 3 - Question 3: load balancing strategy per service.
 * <p>
 * Only alert-notification-service uses the Random strategy. Every other service
 * keeps the default strategy of Spring Cloud LoadBalancer (Round Robin).
 * <p>
 * Set {@code skytrack.loadbalancer.random.enabled=false} to go back to the default
 * strategy for this service too (Partie 3 - Question 2.b).
 */
@Configuration
@ConditionalOnProperty(name = "skytrack.loadbalancer.random.enabled", havingValue = "true", matchIfMissing = true)
@LoadBalancerClient(name = "alert-notification-service",
        configuration = AlertNotificationLoadBalancerConfig.class)
public class LoadBalancerConfiguration {
}
