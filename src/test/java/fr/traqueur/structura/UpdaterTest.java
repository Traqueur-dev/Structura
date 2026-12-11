package fr.traqueur.structura;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SuppressWarnings("removal")
class UpdaterTest {

    @Test
    void aReleaseTagMatchesItsVersion() {
        assertFalse(Updater.isOlder("2.9.0", "v2.9.0"));
    }

    @Test
    void aVersionNewerThanTheLastReleaseIsNotOutdated() {
        assertFalse(Updater.isOlder("2.11.0", "v2.9.0"));
    }

    @Test
    void anOlderVersionIsOutdated() {
        assertTrue(Updater.isOlder("2.2.1", "v2.9.0"));
        assertTrue(Updater.isOlder("2.9", "2.9.1"));
    }

    @Test
    void numbersAreComparedAsNumbers() {
        assertTrue(Updater.isOlder("2.9.0", "2.10.0"));
    }
}
