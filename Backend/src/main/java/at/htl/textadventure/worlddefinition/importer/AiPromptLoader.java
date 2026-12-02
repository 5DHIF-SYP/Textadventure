package at.htl.textadventure.worlddefinition.importer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.*;
import static at.htl.textadventure.worlddefinition.importer.WorldYamlLoader.*;
import static at.htl.textadventure.worlddefinition.importer.WorldContentValidator.require;

/** Uses the same bounded, duplicate-safe external YAML reader as gameplay content. */
public class AiPromptLoader {
    public record Prompt(String instructions,String outputSchema) { }
    public Prompt load(Path directory) {
        var source=new WorldYamlLoader().document(directory.resolve("actions.yaml"),Set.of(1));
        fields(source,"actions.yaml",Set.of("schemaVersion","purpose","llm","context","outputSchema","backend"));
        var llm=map(source.get("llm"),"actions.yaml.llm");
        fields(llm,"actions.yaml.llm",Set.of("responseFormat","instructions"));
        require("JSON".equals(llm.get("responseFormat")),"actions.yaml requires JSON responseFormat");
        var rules=list(llm.get("instructions"),"actions.yaml.llm.instructions");
        require(!rules.isEmpty(),"AI instructions must not be empty");
        var lines=rules.stream().map(rule -> {
            require(rule instanceof String && !((String)rule).isBlank(),"AI instructions must be nonblank strings");
            return (String)rule;
        }).toList();
        var schema=map(source.get("outputSchema"),"actions.yaml.outputSchema");
        require(!list(schema.get("oneOf"),"actions.yaml.outputSchema.oneOf").isEmpty(),"AI schema requires actions");
        try { return new Prompt(String.join("\n",lines),new ObjectMapper().writeValueAsString(schema)); }
        catch(JsonProcessingException invalid) { throw new ContentValidationException("Invalid AI output schema",invalid); }
    }
}
