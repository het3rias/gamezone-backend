package cl.gamezone.service;

/** Validación del RUN chileno (sin puntos ni guion) con módulo 11. */
public final class RunUtil {
    private RunUtil() {}

    public static boolean esValido(String run) {
        if (run == null || !run.matches("(?i)^\\d{6,8}[0-9K]$")) return false;
        String r = run.toUpperCase();
        String cuerpo = r.substring(0, r.length() - 1);
        char dv = r.charAt(r.length() - 1);
        int suma = 0, mult = 2;
        for (int i = cuerpo.length() - 1; i >= 0; i--) {
            suma += Character.getNumericValue(cuerpo.charAt(i)) * mult;
            mult = mult == 7 ? 2 : mult + 1;
        }
        int res = 11 - (suma % 11);
        char esperado = res == 11 ? '0' : res == 10 ? 'K' : (char) ('0' + res);
        return esperado == dv;
    }
}
