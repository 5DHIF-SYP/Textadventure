package at.htl.textadventure.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Service
public class HelpService {

    private final String help;

    public HelpService(@Value("classpath:help/en.txt") Resource helpResource) throws IOException {
        this.help = helpResource.getContentAsString(StandardCharsets.UTF_8).strip();
    }

    public String getHelp() {
        return help;
    }
}
