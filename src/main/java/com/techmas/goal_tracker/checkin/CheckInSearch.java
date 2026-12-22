package com.techmas.goal_tracker.checkin;

import com.techmas.goal_tracker.goal.Goal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CheckInSearch {
    private static final Logger log = LoggerFactory.getLogger(CheckInSearch.class);
    private static final int TOP_K = 5;
    private static final int BATCH_SIZE = 50;
    private final ObjectProvider<VectorStore> vectorStore;

    public CheckInSearch(ObjectProvider<VectorStore> vectorStore) {
        this.vectorStore = vectorStore;
    }

    // The repository save completes first. Search failures must not discard a check-in.
    public void add(CheckIn checkIn) {
        VectorStore store = vectorStore.getIfAvailable();
        if (store == null || !hasNote(checkIn)) {
            return;
        }
        try {
            store.add(List.of(toDocument(checkIn)));
        } catch (RuntimeException exception) {
            log.warn("Could not index check-in {} ({}); use reindex to retry",
                    checkIn.getId(), exception.getClass().getSimpleName());
        }
    }

    public int addAll(List<CheckIn> checkIns) {
        // Check availability even if there are no notes to index.
        VectorStore store = store();
        List<Document> documents = checkIns.stream().filter(CheckInSearch::hasNote)
                .map(CheckInSearch::toDocument).toList();
        try {
            for (int start = 0; start < documents.size(); start += BATCH_SIZE) {
                store.add(documents.subList(start, Math.min(start + BATCH_SIZE, documents.size())));
            }
        } catch (RuntimeException exception) {
            throw unavailable("Could not reindex check-ins; retry the reindex request", exception);
        }
        return documents.size();
    }

    public List<Document> search(Goal goal, String query) {
        VectorStore store = store();
        try {
            return store.similaritySearch(SearchRequest.builder().query(query).topK(TOP_K)
                    .filterExpression(goalFilter(goal.getId())).build());
        } catch (RuntimeException exception) {
            throw unavailable("Could not search check-ins; try again later", exception);
        }
    }

    public void removeGoal(Goal goal) {
        VectorStore store = vectorStore.getIfAvailable();
        if (store != null) {
            try {
                store.delete(goalFilter(goal.getId()));
            } catch (RuntimeException exception) {
                // Let the goal-deletion transaction roll back rather than silently orphan vectors.
                throw unavailable("Could not delete search data; try deleting the goal again", exception);
            }
        }
    }

    public static Long checkInId(Document document) {
        return Long.valueOf(document.getMetadata().get("checkInId").toString());
    }

    private VectorStore store() {
        VectorStore store = vectorStore.getIfAvailable();
        if (store == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Search is switched off: run with the supabase and ai profiles");
        }
        return store;
    }

    private static boolean hasNote(CheckIn checkIn) {
        return checkIn.getNote() != null && !checkIn.getNote().isBlank();
    }

    private static Filter.Expression goalFilter(Long goalId) {
        return new FilterExpressionBuilder().eq("goalId", goalId.toString()).build();
    }

    private static Document toDocument(CheckIn checkIn) {
        String id = UUID.nameUUIDFromBytes(("check-in-" + checkIn.getId())
                .getBytes(StandardCharsets.UTF_8)).toString();
        // Strings preserve the full range of database IDs across JSON implementations.
        return new Document(id, checkIn.getNote(), Map.of(
                "goalId", checkIn.getGoalId().toString(),
                "checkInId", checkIn.getId().toString(),
                "weekOf", checkIn.getWeekOf().toString()));
    }

    private static ResponseStatusException unavailable(String detail, RuntimeException cause) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, detail, cause);
    }
}
