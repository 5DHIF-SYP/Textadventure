package at.htl.textadventure.worlddefinition;

import java.util.Objects;
import java.util.Optional;

/** Small checks shared by the definition records. */
final class Keys {

    private Keys() {
    }

    static void require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }

    /** Optional record components from YAML: the Optional itself must exist, a present value must not be blank. */
    @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
    static void optional(Optional<String> value, String field) {
        Objects.requireNonNull(value, field + " must not be null (use Optional.empty())");
        value.ifPresent(v -> require(v, field));
    }
}
