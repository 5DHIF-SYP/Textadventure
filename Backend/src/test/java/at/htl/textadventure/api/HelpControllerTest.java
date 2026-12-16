package at.htl.textadventure.api;

import at.htl.textadventure.application.HelpService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HelpController.class)
@Import(HelpService.class)
class HelpControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("E13-02 / E13-11 (partial): API help loads English content from resources")
    void helpReturnsEnglishContentAsJson() throws Exception {
        mockMvc.perform(get("/api/help").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message", startsWith("Welcome to Textadventure.")))
                .andExpect(jsonPath("$.message", containsString("GET /api/hello")))
                .andExpect(jsonPath("$.message", containsString("GET /api/help")))
                .andExpect(jsonPath("$.message", containsString("POST /api/sessions")))
                .andExpect(jsonPath("$.message", containsString("POST /api/sessions/school")))
                .andExpect(jsonPath("$.message", containsString("GET /api/sessions/current")))
                .andExpect(jsonPath("$.message", containsString("DELETE /api/sessions/current")))
                .andExpect(jsonPath("$.message", containsString("GET /api/realtime")))
                .andExpect(jsonPath("$.message", containsString("POST /api/game/commands")))
                .andExpect(jsonPath("$.message", containsString("Authorization: Bearer <token>")))
                .andExpect(jsonPath("$.message", containsString("A school account can sign in again to recover saved progress.")))
                .andExpect(jsonPath("$.message", containsString("Gameplay commands require an imported world and an initialized player.")));
    }

    @Test
    @DisplayName("E13-11 (partial): API help is read-only and does not accept commands")
    void helpDoesNotAcceptCommands() throws Exception {
        mockMvc.perform(post("/api/help")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"move north\"}"))
                .andExpect(status().isMethodNotAllowed());
    }
}
