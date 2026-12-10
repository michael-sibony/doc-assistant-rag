package io.github.michaelsibony.docassistant.llm;

import io.github.michaelsibony.docassistant.store.ScoredPassage;
import java.util.List;

/** Réponse rédigée par un modèle de langage, contraint par le prompt à citer ses extraits. */
public final class OpenAiAnswerGenerator implements AnswerGenerator {

    private final OpenAiCompatibleClient client;
    private final PromptBuilder prompts;
    private final String model;

    public OpenAiAnswerGenerator(OpenAiCompatibleClient client, PromptBuilder prompts, String model) {
        this.client = client;
        this.prompts = prompts;
        this.model = model;
    }

    @Override
    public Generation generate(String question, List<ScoredPassage> passages) {
        String content = client.complete(prompts.system(), prompts.user(question, passages)).strip();
        if (content.contains(PromptBuilder.NO_ANSWER_MARKER)) {
            return new Generation.NoAnswer();
        }
        return new Generation.Text(content);
    }

    @Override
    public String name() {
        return model;
    }
}
