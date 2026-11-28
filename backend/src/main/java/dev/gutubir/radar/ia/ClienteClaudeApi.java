package dev.gutubir.radar.ia;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.TextBlock;
import java.nio.file.Path;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Claude via SDK oficial. A chave vem de ANTHROPIC_API_KEY ou do arquivo .env na pasta do projeto
 * (linha ANTHROPIC_API_KEY=...). O .env está no .gitignore.
 */
@Component
public class ClienteClaudeApi implements ClienteClaude {

    static final String MODELO = "claude-opus-5-5";

    private final AnthropicClient client;

    public ClienteClaudeApi(@Value("${radar.home}") String home) {
        String chave = dev.gutubir.radar.Segredos.ler(Path.of(home, ".env"), "ANTHROPIC_API_KEY");
        this.client = chave == null ? null : AnthropicOkHttpClient.builder().apiKey(chave).build();
    }

    @Override
    public boolean disponivel() {
        return client != null;
    }

    @Override
    public String texto(String sistema, String usuario, int maxTokens) {
        if (client == null) {
            throw new IaException("IA desligada: configure ANTHROPIC_API_KEY no arquivo .env");
        }
        MessageCreateParams params = MessageCreateParams.builder()
                .model(MODELO)
                .maxTokens(maxTokens)
                .system(sistema)
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.MEDIUM).build())
                .addUserMessage(usuario)
                .build();
        Message resposta;
        try {
            resposta = client.messages().create(params);
        } catch (AnthropicServiceException e) {
            throw new IaException("A API do Claude respondeu erro " + e.statusCode() + ": " + e.getMessage(), e);
        } catch (RuntimeException e) {
            throw new IaException("Falha ao chamar o Claude: " + e.getMessage(), e);
        }
        String motivo = resposta.stopReason().map(Object::toString).orElse("");
        if (motivo.equalsIgnoreCase("refusal")) {
            throw new IaException("O Claude recusou este pedido; o texto ficou sem IA.");
        }
        String texto = resposta.content().stream().flatMap(b -> b.text().stream()).map(TextBlock::text)
                .collect(Collectors.joining());
        if (motivo.equalsIgnoreCase("max_tokens")) {
            throw new IaException("A resposta da IA foi cortada (limite de tamanho).");
        }
        return texto;
    }
}
