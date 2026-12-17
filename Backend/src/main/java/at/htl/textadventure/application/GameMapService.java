package at.htl.textadventure.application;

import at.htl.textadventure.api.dto.GameMapResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the authored Markdown map on every request so edits appear without a rebuild or restart. */
@Service
public class GameMapService {
    private static final int MAX_BYTES = 128 * 1024;
    private final Path mapPath;

    public GameMapService(@Value("${app.map-content.path}") String mapPath) {
        // Resolve relative paths on disk, outside the servlet context.
        this.mapPath = Path.of(mapPath);
    }

    public GameMapResponse map(String requestedFloor) {
        String floor = requestedFloor == null ? "" : requestedFloor.trim().toLowerCase();
        if (!floor.equals("eg") && !floor.equals("og")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "floor must be eg or og");
        }
        try {
            if (!Files.isRegularFile(mapPath) || Files.size(mapPath) > MAX_BYTES) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Map content is unavailable");
            }
            String markdown = Files.readString(mapPath, StandardCharsets.UTF_8);
            String heading = floor.equals("eg") ? "Erdgeschoss (EG)" : "Obergeschoss (OG)";
            Pattern section = Pattern.compile("(?ms)^##\\s+" + Pattern.quote(heading)
                    + "\\s*\\R```(?:text)?\\s*\\R(.*?)^```\\s*$");
            Matcher matcher = section.matcher(markdown);
            if (!matcher.find()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Map content must contain exactly one fenced " + heading + " diagram");
            }
            String diagram = matcher.group(1).replace("\r\n", "\n");
            if (diagram.isBlank() || matcher.find()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Map content must contain exactly one nonempty fenced " + heading + " diagram");
            }
            return new GameMapResponse(floor, diagram);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Map content is unavailable");
        }
    }
}
