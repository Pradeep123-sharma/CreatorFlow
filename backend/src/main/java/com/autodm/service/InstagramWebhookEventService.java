package com.autodm.service;

import com.autodm.dto.ResolvedCommentEvent;
import com.autodm.enums.ActivityEventType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

@Service
public class InstagramWebhookEventService {

    private static final String INSERT_EVENT_SQL = """
            INSERT INTO instagram_webhook_events (
                user_id,
                instagram_account_id,
                ig_account_id,
                comment_id,
                comment_text,
                commenter_id,
                commenter_username,
                media_id,
                event_timestamp,
                status,
                retry_count
            )
            SELECT
                a.user_id,
                a.id,
                a.ig_user_id,
                ?,
                ?,
                ?,
                ?,
                ?,
                ?,
                'PENDING',
                0
            FROM instagram_accounts a
            WHERE a.id = ?
              AND a.user_id = ?
              AND a.ig_user_id = ?
            ON DUPLICATE KEY UPDATE
                id = instagram_webhook_events.id
            """;

    private final JdbcTemplate jdbcTemplate;
    private final ActivityLogService activityLogService;

    public InstagramWebhookEventService(JdbcTemplate jdbcTemplate) {
        this(jdbcTemplate, null);
    }

    @Autowired
    public InstagramWebhookEventService(
            JdbcTemplate jdbcTemplate,
            ActivityLogService activityLogService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.activityLogService = activityLogService;
    }

    @Transactional
    public void storeEvents(List<ResolvedCommentEvent> resolvedEvents) {
        if (resolvedEvents == null) {
            throw new IllegalArgumentException("Resolved events cannot be null");
        }
        if (resolvedEvents.isEmpty()) {
            return;
        }

        int[] results = jdbcTemplate.batchUpdate(INSERT_EVENT_SQL, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                ResolvedCommentEvent resolved = resolvedEvents.get(i);
                var event = resolved.event();

                ps.setString(1, event.commentId());
                setNullableString(ps, 2, event.commentText());
                setNullableString(ps, 3, event.commenterId());
                setNullableString(ps, 4, event.commenterUsername());
                ps.setString(5, event.mediaId());
                if (event.eventTimestamp() == null) {
                    ps.setNull(6, Types.BIGINT);
                } else {
                    ps.setLong(6, event.eventTimestamp());
                }
                ps.setLong(7, resolved.accountId());
                ps.setLong(8, resolved.userId());
                ps.setString(9, event.igAccountId());
            }

            @Override
            public int getBatchSize() {
                return resolvedEvents.size();
            }
        });

        if (activityLogService != null && results != null) {
            for (int i = 0; i < resolvedEvents.size() && i < results.length; i++) {
                if (results[i] == 1) {
                    ResolvedCommentEvent resolved = resolvedEvents.get(i);
                    var event = resolved.event();
                    activityLogService.record(
                            resolved.userId(),
                            resolved.accountId(),
                            event.igAccountId(),
                            null,
                            null,
                            null,
                            null,
                            event.commentId(),
                            event.commenterUsername(),
                            event.commentText(),
                            ActivityEventType.COMMENT_RECEIVED,
                            (StoryReply.isStory(event.commentId()) ? "Story reply on media " : "Comment received on media ")
                                    + event.mediaId()
                    );
                }
            }
        }
    }

    private static void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, value);
        }
    }
}
