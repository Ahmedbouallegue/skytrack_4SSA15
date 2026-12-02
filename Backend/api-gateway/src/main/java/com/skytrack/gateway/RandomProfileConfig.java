package com.skytrack.gateway;

import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("random")
@LoadBalancerClient(name = "iot-sensor-service", configuration = IotLoadBalancerConfig.class)
public class RandomProfileConfig {
}
