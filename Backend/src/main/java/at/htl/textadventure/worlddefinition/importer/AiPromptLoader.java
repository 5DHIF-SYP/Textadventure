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
        var adapted=new LinkedHashMap<String,Object>();schema.forEach((k,v) -> adapted.put((String)k,v));
        var actions=new ArrayList<Object>(list(schema.get("oneOf"),"oneOf"));
        var existingTypes=new HashSet<String>();
        var entity=Map.of("type","string","minLength",1);var amount=Map.of("type","integer","minimum",1,"maximum",Integer.MAX_VALUE);
        for(int i=0;i<actions.size();i++) {
            var action=map(actions.get(i),"action schema");var properties=map(action.get("properties"),"action properties");
            if(properties.get("type") instanceof Map<?,?> type && type.get("const") instanceof String name) existingTypes.add(name);
            if(properties.get("type") instanceof Map<?,?> type && "PICK_UP".equals(type.get("const"))) {
                var copy=new LinkedHashMap<String,Object>();action.forEach((k,v) -> copy.put((String)k,v));
                var props=new LinkedHashMap<String,Object>();properties.forEach((k,v) -> props.put((String)k,v));props.put("amount",amount);copy.put("properties",props);actions.set(i,copy);
            }
        }
        if(!existingTypes.contains("BUY")) actions.add(action("BUY",Map.of("itemKey",entity,"npcKey",entity,"amount",amount),List.of("type","itemKey","npcKey")));
        if(!existingTypes.contains("EXCHANGE")) actions.add(action("EXCHANGE",Map.of("itemKey",entity,"targetKey",entity,"npcKey",entity,"amount",amount),List.of("type","itemKey","targetKey","npcKey","amount")));
        if(!existingTypes.contains("INTERACT")) actions.add(action("INTERACT",Map.of("targetKey",entity,"interaction",Map.of("enum",List.of("PET","INTERACT"))),List.of("type","targetKey","interaction")));
        if(!existingTypes.contains("OPEN")) actions.add(action("OPEN",Map.of("targetKey",entity),List.of("type","targetKey")));
        if(!existingTypes.contains("GIVE")) actions.add(action("GIVE",Map.of("itemKey",entity,"npcKey",entity),List.of("type","itemKey","npcKey")));
        if(!existingTypes.contains("CHOOSE")) actions.add(action("CHOOSE",Map.of("npcKey",entity,"choice",amount),List.of("type","npcKey","choice")));
        adapted.put("oneOf",actions);
        try { return new Prompt(String.join("\n",lines)+"\nUse BUY/EXCHANGE for visible shop offers. Use INTERACT with PET or INTERACT for authored object actions. Shop items are offers, not ground items.",new ObjectMapper().writeValueAsString(adapted)); }
        catch(JsonProcessingException invalid) { throw new ContentValidationException("Invalid AI output schema",invalid); }
    }
    private Map<String,Object> action(String type,Map<String,?> fields,List<String> required) {
        var properties=new LinkedHashMap<String,Object>();properties.put("type",Map.of("const",type));properties.putAll(fields);
        return Map.of("type","object","properties",properties,"required",required,"additionalProperties",false);
    }
}
