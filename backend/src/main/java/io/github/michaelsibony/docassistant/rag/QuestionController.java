package io.github.michaelsibony.docassistant.rag;

import io.github.michaelsibony.docassistant.document.DocumentType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/questions")
@Tag(name = "Questions", description = "Questions en langage naturel sur les documents déposés")
public class QuestionController {

    public record QuestionRequest(
            @NotBlank @Size(max = 500) String question,
            DocumentType documentType,
            @Min(1) @Max(RagService.MAX_TOP_K) Integer topK) {
    }

    public enum AnswerStatus {
        ANSWERED,
        NOT_FOUND
    }

    public record AnswerResponse(
            AnswerStatus status,
            String answer,
            List<Source> sources,
            String generator,
            long durationMs) {
    }

    private final RagService ragService;

    public QuestionController(RagService ragService) {
        this.ragService = ragService;
    }

    @PostMapping
    @Operation(summary = "Poser une question",
            description = "Répond à partir des passages les plus proches et cite chacun d'eux par son numéro.")
    public AnswerResponse ask(@Valid @RequestBody QuestionRequest request) {
        long start = System.nanoTime();
        Answer answer = ragService.ask(new Question(request.question().strip(), request.documentType(), request.topK()));
        long durationMs = (System.nanoTime() - start) / 1_000_000;
        return switch (answer) {
            case Answer.Answered(String text, List<Source> sources, String generator) ->
                    new AnswerResponse(AnswerStatus.ANSWERED, text, sources, generator, durationMs);
            case Answer.NotFound(String reason, List<Source> sources, String generator) ->
                    new AnswerResponse(AnswerStatus.NOT_FOUND, reason, sources, generator, durationMs);
        };
    }
}
