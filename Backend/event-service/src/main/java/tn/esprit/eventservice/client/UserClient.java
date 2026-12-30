package tn.esprit.eventservice.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "user-service", configuration = CallerBearer.class)
public interface UserClient {

    /** Reserve aux administrateurs cote User Service. */
    @GetMapping("/api/users/{id}")
    User getUser(@PathVariable("id") Long id);

    /** Profil metier (id numerique) de l'appelant, retrouve a partir de son jeton. */
    @GetMapping("/api/users/me")
    User getCurrentUser();

    @JsonIgnoreProperties(ignoreUnknown = true)
    record User(Long id, String username, Boolean active) {
    }
}
