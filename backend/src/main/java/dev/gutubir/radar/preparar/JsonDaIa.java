package dev.gutubir.radar.preparar;

import dev.gutubir.radar.ia.IaException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Lê o JSON que a IA devolve, tolerando cercas de código e texto em volta. */
final class JsonDaIa {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private JsonDaIa() {}

    static JsonNode ler(String texto) {
        int ini = texto.indexOf('{');
        int fim = texto.lastIndexOf('}');
        if (ini < 0 || fim <= ini) {
            throw new IaException("A IA não devolveu JSON.");
        }
        try {
            return JSON.readTree(texto.substring(ini, fim + 1));
        } catch (RuntimeException e) {
            throw new IaException("JSON inválido da IA: " + e.getMessage(), e);
        }
    }

    static String escrever(Object o) {
        return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(o);
    }

    static <T> T converter(String json, Class<T> tipo) {
        return JSON.readValue(json, tipo);
    }
}
