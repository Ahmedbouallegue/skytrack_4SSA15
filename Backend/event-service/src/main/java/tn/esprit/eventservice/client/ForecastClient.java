package tn.esprit.eventservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "forecast-service", configuration = CallerBearer.class)
public interface ForecastClient {

    /** date au format AAAA-MM-JJ ; au plus une prevision par ville et par date. */
    @GetMapping("/api/forecasts")
    List<Forecast> getForecasts(@RequestParam("cityId") Long cityId, @RequestParam("date") String date);

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Forecast(Long cityId, String date, String summary, WeatherDetail weatherDetail) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WeatherDetail(Double temperature, Double humidity, Double windSpeed, Double pressure) {
    }
}
