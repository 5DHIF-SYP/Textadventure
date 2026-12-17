package at.htl.textadventure.api;

import at.htl.textadventure.application.GameMapService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = GameMapController.class, properties = "app.map-content.path=../Story/map/Map.md")
@Import(GameMapService.class)
class GameMapControllerTest {
    @Autowired private MockMvc mvc;

    @Test
    void servesTheAuthoredDiagramFromOutsideTheWebRoot() throws Exception {
        mvc.perform(get("/api/game/map").param("floor", "eg"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.floor").value("eg"))
                .andExpect(jsonPath("$.content", containsString("@")));
        mvc.perform(get("/api/game/map").param("floor", "basement"))
                .andExpect(status().isBadRequest());
    }
}
