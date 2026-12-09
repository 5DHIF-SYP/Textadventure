package at.htl.textadventure.api;

import at.htl.textadventure.api.dto.HelpResponse;
import at.htl.textadventure.application.HelpService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/help")
public class HelpController {

    private final HelpService helpService;

    public HelpController(HelpService helpService) {
        this.helpService = helpService;
    }

    @GetMapping
    public HelpResponse help() {
        return new HelpResponse(helpService.getHelp());
    }
}
