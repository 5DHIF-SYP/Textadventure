package at.htl.textadventure.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test-Endpunkt, damit das Frontend prüfen kann, ob das Backend erreichbar ist.
 * Kann entfernt werden, sobald echte Endpunkte existieren.
 */
@RestController
@RequestMapping("/api")
public class HelloController {

    public record HelloResponse(String message) {
    }

    @GetMapping("/hello")
    public HelloResponse hello() {
        return new HelloResponse("You are standing in an empty repository. Exits: north.");
    }
}
