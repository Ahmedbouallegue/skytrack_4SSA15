package tn.esprit.eventservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "location-service", configuration = CallerBearer.class)
public interface LocationClient {

    @GetMapping("/api/cities/{id}")
    City getCity(@PathVariable("id") Long id);

    @JsonIgnoreProperties(ignoreUnknown = true)
    record City(Long id, String name, String regionName, String country) {
    }
}
