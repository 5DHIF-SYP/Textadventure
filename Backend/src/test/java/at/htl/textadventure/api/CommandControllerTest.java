package at.htl.textadventure.api;

import at.htl.textadventure.application.WorldTransactions;
import at.htl.textadventure.application.game.GameViewProjector;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.application.GameCommandService;
import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.CommandDetails;
import at.htl.textadventure.application.game.GameCommandResult;
import at.htl.textadventure.application.game.GameView;
import at.htl.textadventure.application.session.StoredPlayerSession;
import at.htl.textadventure.domain.Tile;
import at.htl.textadventure.domain.WorldMap;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.engine.DefaultGameEngine;
import at.htl.textadventure.engine.GameState;
import at.htl.textadventure.engine.PlayerState;
import at.htl.textadventure.engine.RejectionCode;
import at.htl.textadventure.engine.WorldState;
import at.htl.textadventure.worlddefinition.GameContent;
import at.htl.textadventure.worlddefinition.ItemDefinition;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import java.util.stream.Stream;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CommandController.class)
@Import(GameCommandService.class)
class CommandControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoSpyBean
    private GameCommandService gameCommandService;

    @MockitoBean
    private CurrentPlayerResolver currentPlayer;

    @MockitoBean private PlayerStateRepository players;
    @MockitoBean private WorldTransactions transactions;
    @MockitoBean private GameViewProjector views;

    private final PlayerIdentity player = new PlayerIdentity(UUID.randomUUID(), "Explorer");
    private static final GameView ENTRANCE = new GameView(
            new GameView.Location("Entrance Hall", "You are standing inside the school entrance."),
            Map.of(at.htl.textadventure.domain.Direction.NORTH, "A corridor stretches ahead.",
                    at.htl.textadventure.domain.Direction.EAST, "You see a classroom door.",
                    at.htl.textadventure.domain.Direction.SOUTH, "The entrance doors are closed.",
                    at.htl.textadventure.domain.Direction.WEST, "A noticeboard hangs on the wall."));

    @BeforeEach
    void authenticatedPlayer() {
        when(currentPlayer.resolve(any())).thenReturn(new StoredPlayerSession(player, Instant.MAX));
    }

    @ParameterizedTest
    @MethodSource("validCommands")
    @DisplayName("E01-01 (partial) / E13-09: forwards raw text to the application boundary")
    void forwardsTextUnchangedAndReportsMissingEngine(String text) throws Exception {
        mockMvc.perform(post("/api/game/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("text", text))))
                .andExpect(status().isNotImplemented())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.code").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value(
                        "Commands cannot be executed yet. The game engine is not connected."));

        verify(gameCommandService).submit(player, text);
    }

    static Stream<String> validCommands() {
        return Stream.of("look", "  Go north!  ", "look at the caf\u00e9 \uD83D\uDDDD", "x".repeat(1000));
    }

    @Test
    void legacyRouteRemainsAvailable() throws Exception {
        mockMvc.perform(post("/api/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"look\"}"))
                .andExpect(status().isNotImplemented())
                .andExpect(jsonPath("$.code").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.message").isString());

        verify(gameCommandService).submit(player, "look");
    }

    @Test
    @DisplayName("E13-09: renders an accepted outcome with the authoritative player view")
    void returnsAcceptedOutcomeAndView() throws Exception {
        doReturn(new GameCommandResult(GameCommandResult.Outcome.OK, "You look around.\nYou can see a noticeboard.", null, ENTRANCE))
                .when(gameCommandService).submit(player, "look");

        mockMvc.perform(post("/api/game/commands").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"look\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.message").value("You look around.\nYou can see a noticeboard."))
                .andExpect(jsonPath("$.view.location.name").value("Entrance Hall"))
                .andExpect(jsonPath("$.view.location.description").value("You are standing inside the school entrance."))
                .andExpect(jsonPath("$.view.directions.north").value("A corridor stretches ahead."))
                .andExpect(jsonPath("$.view.directions.east").value("You see a classroom door."))
                .andExpect(jsonPath("$.view.directions.south").value("The entrance doors are closed."))
                .andExpect(jsonPath("$.view.directions.west").value("A noticeboard hangs on the wall."))
                .andExpect(jsonPath("$.view.gameTime").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.inventory").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.code").doesNotHaveJsonPath());
    }

    @ParameterizedTest
    @MethodSource("inventories")
    @DisplayName("E05-02 / E05-04 / E13-06: exposes the engine backpack at the top level")
    void returnsEngineInventory(Map<String, Integer> carriedItems, String expectedJson) throws Exception {
        var world = new WorldMap(List.of(new Tile("entrance", "A school entrance.", true, false)), List.of());
        var content = GameContent.builder(world, "entrance")
                .carryCapacityKg(25)
                .item(new ItemDefinition("battery", "Battery", "A battery.", 0.125, 3, Optional.empty()))
                .item(new ItemDefinition("flashlight", "Flashlight", "A flashlight.", 0.5, 1, Optional.empty()))
                .build();
        var state = new GameState(new PlayerState("entrance", carriedItems, Map.of()), WorldState.initial(content));
        var inventory = new DefaultGameEngine(content).inventory(state);
        doReturn(new GameCommandResult(GameCommandResult.Outcome.OK, "You check your backpack.", null, ENTRANCE, null, inventory))
                .when(gameCommandService).submit(player, "show inventory");

        mockMvc.perform(post("/api/game/commands").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"show inventory\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath())
                .andExpect(content().json(expectedJson));
    }

    static Stream<Arguments> inventories() {
        return Stream.of(
                Arguments.of(Map.of("flashlight", 1, "battery", 3), """
                        {"inventory":{"items":[
                          {"key":"battery","name":"Battery","amount":3,"weightKg":0.125},
                          {"key":"flashlight","name":"Flashlight","amount":1,"weightKg":0.5}
                        ],"weightKg":0.875,"capacityKg":25}}
                        """),
                Arguments.of(Map.of(), """
                        {"inventory":{"items":[],"weightKg":0,"capacityKg":25}}
                        """));
    }

    @ParameterizedTest
    @MethodSource("resultDetails")
    @DisplayName("E13-09: preserves the typed optional result for active quests and game time")
    void returnsOptionalCommandDetails(CommandDetails details, String expectedJson) throws Exception {
        doReturn(new GameCommandResult(GameCommandResult.Outcome.OK, "Here it is.", null, ENTRANCE, details, null))
                .when(gameCommandService).submit(player, "look");

        mockMvc.perform(post("/api/game/commands").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"look\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.inventory").doesNotHaveJsonPath())
                .andExpect(content().json(expectedJson));
    }

    static Stream<Arguments> resultDetails() {
        return Stream.of(
                Arguments.of(new CommandDetails.ActiveQuests(
                                List.of(new CommandDetails.Quest("Find the key", List.of("Check the office")))),
                        """
                        {"result":{"kind":"active-quests","quests":[
                          {"title":"Find the key","objectives":["Check the office"]}
                        ]}}
                        """),
                Arguments.of(new CommandDetails.GameTimeResult(new CommandDetails.CalendarTime("2026-11-25", "08:15")),
                        """
                        {"result":{"kind":"game-time","gameTime":{"date":"2026-11-25","time":"08:15"}}}
                        """));
    }

    @Test
    @DisplayName("E02-04 / NFR-10: a gameplay rejection is a structured HTTP 200 response")
    void returnsDomainRejectionAsKnownOutcome() throws Exception {
        doReturn(new GameCommandResult(GameCommandResult.Outcome.REJECTED, "You cannot go that way.", RejectionCode.MOVE_BLOCKED, null))
                .when(gameCommandService).submit(player, "go north");

        mockMvc.perform(post("/api/game/commands").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"go north\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("rejected"))
                .andExpect(jsonPath("$.code").value("MOVE_BLOCKED"))
                .andExpect(jsonPath("$.message").value("You cannot go that way."))
                .andExpect(jsonPath("$.inventory").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.view").doesNotHaveJsonPath());
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    @DisplayName("NFR-06 / NFR-10: invalid JSON or text never reaches the application boundary")
    void rejectsInvalidRequests(String body) throws Exception {
        mockMvc.perform(post("/api/game/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value(
                        "Please send a command as JSON with a non-blank 'text' string of at most 1000 characters."));

        verifyNoInteractions(gameCommandService);
    }

    static Stream<String> invalidRequests() {
        return Stream.of(
                "{}", "{\"text\":null}", "{\"text\":\"\"}", "{\"text\":\" \\t\\n\"}",
                "{\"text\":\"" + "x".repeat(1001) + "\"}",
                "{\"text\":42}", "{\"text\":1.5}", "{\"text\":true}",
                "{\"text\":[]}", "{\"text\":{}}", "{\"text\":", "[]", "42", "null", "");
    }

    @ParameterizedTest
    @ValueSource(strings = {"text/plain", "application/xml"})
    @DisplayName("NFR-06: command submission requires a JSON request")
    void rejectsUnsupportedContentTypes(String contentType) throws Exception {
        mockMvc.perform(post("/api/game/commands").contentType(contentType).content("look"))
                .andExpect(status().isUnsupportedMediaType());

        verifyNoInteractions(gameCommandService);
    }
}
