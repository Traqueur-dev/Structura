package fr.traqueur.structura;

import fr.traqueur.structura.annotations.validation.Min;
import fr.traqueur.structura.api.Loadable;
import fr.traqueur.structura.api.Structura;
import fr.traqueur.structura.exceptions.StructuraException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Configurable enums whose constants have a body")
class EnumConstantBodyTest {

    public enum Reward implements Loadable {
        COINS {
            @Override
            public String describe() {
                return amount + " coins";
            }
        },
        XP {
            @Override
            public String describe() {
                return amount + " xp";
            }
        };

        @Min(1)
        public int amount = 1;

        public abstract String describe();
    }

    public enum Limit implements Loadable {
        DAILY;

        @Min(1)
        public int max;
    }

    @Test
    @DisplayName("the fields of a constant with a body are filled")
    void fillsConstantsWithBody() {
        Structura.parseEnum("coins:\n  amount: 50\nxp:\n  amount: 200\n", Reward.class);
        assertEquals("50 coins", Reward.COINS.describe());
        assertEquals("200 xp", Reward.XP.describe());
    }

    @Test
    @DisplayName("the fields of a constant with a body are validated")
    void validatesConstantsWithBody() {
        StructuraException error = assertThrows(StructuraException.class,
                () -> Structura.parseEnum("coins:\n  amount: 0\nxp:\n  amount: 2\n", Reward.class));
        assertEquals("2:11: Value must be at least 1 (coins.amount)", error.getMessage());
    }

    @Test
    @DisplayName("a validation error points at the field's value")
    void validationErrorNamesTheField() {
        StructuraException error = assertThrows(StructuraException.class,
                () -> Structura.parseEnum("daily:\n  max: 0\n", Limit.class));
        assertEquals("2:8: Value must be at least 1 (daily.max)", error.getMessage());
    }
}
