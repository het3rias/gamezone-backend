package cl.gamezone;

import cl.gamezone.service.RunUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RunUtilTest {
    @Test void aceptaRunValidoConDigitoNumerico() { assertTrue(RunUtil.esValido("190110222")); assertTrue(RunUtil.esValido("123456785")); }
    @Test void aceptaRunValidoConK() { assertTrue(RunUtil.esValido("12345670K")); assertTrue(RunUtil.esValido("12345670k")); }
    @Test void rechazaDigitoVerificadorIncorrecto() { assertFalse(RunUtil.esValido("190110225")); }
    @Test void rechazaFormatoInvalido() {
        assertFalse(RunUtil.esValido("19.011.022-2"));
        assertFalse(RunUtil.esValido("12345"));
        assertFalse(RunUtil.esValido(""));
        assertFalse(RunUtil.esValido(null));
    }
}
