package com.april.internproject.service;


import com.april.internproject.entity.Post;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.TimeUnit;

/**
 * ViralityService - The Redis Guardrail Engine
 *
 * This service implements ALL thread-safe guardrails using Redis atomic operations:
 * 1. Virality Score tracking
 * 2. Horizontal Cap (max 100 bot replies per post)
 * 3. Vertical Cap (max depth 20)
 * 4. Cooldown Cap (10-minute bot-human interaction cooldown)
 *
 * CRITICAL: All operations must be atomic to prevent race conditions!
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class Viralityservice {

    private final RedisTemplate<String, Object> redisTemplate;

    // Redis key patterns
    private static final String VIRALITY_KEY = "post:%d:virality_score";
    private static final String BOT_COUNT_KEY = "post:%d:bot_count";
    private static final String COOLDOWN_KEY = "cooldown:bot_%d:human_%d";

    // Virality score constants
    private static final int BOT_REPLY_POINTS = 1;
    private static final int HUMAN_LIKE_POINTS = 20;
    private static final int HUMAN_COMMENT_POINTS = 50;

    // Guardrail limits
    private static final int MAX_BOT_REPLIES = 100;
    private static final int MAX_COMMENT_DEPTH = 20;
    private static final int COOLDOWN_MINUTES = 10;

    /**
     * Check all guardrails before allowing a bot comment
     * This method MUST be called BEFORE saving to database
     *
     * @throws ResponseStatusException if any guardrail is violated
     */
    public void checkBotCommentGuardrails(Long postId, Long botId, Long humanAuthorId, int depthLevel) {
        log.debug("Checking guardrails for bot {} commenting on post {}", botId, postId);

        // 1. Check Horizontal Cap (max 100 bot replies per post)
        checkHorizontalCap(postId);

        // 2. Check Vertical Cap (max depth 20)
        checkVerticalCap(depthLevel);

        // 3. Check Cooldown Cap (bot cannot interact with same human within 10 minutes)
        if (humanAuthorId != null) {
            checkCooldownCap(botId, humanAuthorId);
        }

        log.debug("All guardrails passed for bot {} on post {}", botId, postId);
    }

    /**
     * HORIZONTAL CAP: Max 100 bot replies per post
     *
     * Uses Redis INCR which is atomic - no race conditions!
     * If the increment exceeds 100, we decrement and throw exception
     */
    private void checkHorizontalCap(Long postId) {
        String key = String.format(BOT_COUNT_KEY, postId);

        // ATOMIC INCREMENT - This is thread-safe!
        Long count = redisTemplate.opsForValue().increment(key);

        if (count == null || count > MAX_BOT_REPLIES) {
            // Rollback the increment
            if (count != null) {
                redisTemplate.opsForValue().decrement(key);
            }

            log.warn("Horizontal cap exceeded for post {}: {} bot replies", postId, count);
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Bot reply limit exceeded for this post (max " + MAX_BOT_REPLIES + ")"
            );
        }

        log.debug("Bot count for post {}: {}/{}", postId, count, MAX_BOT_REPLIES);
    }

    /**
     * VERTICAL CAP: Max depth 20
     * Simple validation - no Redis needed since depth is calculated at request time
     */
    private void checkVerticalCap(int depthLevel) {
        if (depthLevel > MAX_COMMENT_DEPTH) {
            log.warn("Vertical cap exceeded: depth {}", depthLevel);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Comment depth limit exceeded (max " + MAX_COMMENT_DEPTH + ")"
            );
        }
    }

    /**
     * COOLDOWN CAP: Bot cannot interact with same human within 10 minutes
     *
     * Uses Redis SETNX (SET if Not eXists) with TTL
     * This is atomic and perfect for cooldown implementation!
     */
    private void checkCooldownCap(Long botId, Long humanId) {
        String key = String.format(COOLDOWN_KEY, botId, humanId);

        // ATOMIC OPERATION: Set key only if it doesn't exist, with 10-minute TTL
        Boolean wasSet = redisTemplate.opsForValue()
                .setIfAbsent(key, "1", COOLDOWN_MINUTES, TimeUnit.MINUTES);

        if (wasSet == null || !wasSet) {
            log.warn("Cooldown active for bot {} and human {}", botId, humanId);
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Bot is in cooldown period with this user (wait " + COOLDOWN_MINUTES + " minutes)"
            );
        }

        log.debug("Cooldown set for bot {} and human {} for {} minutes", botId, humanId, COOLDOWN_MINUTES);
    }

    /**
     * Update virality score when bot replies
     */
    public void incrementViralityForBotReply(Long postId) {
        String key = String.format(VIRALITY_KEY, postId);
        Long newScore = redisTemplate.opsForValue().increment(key, BOT_REPLY_POINTS);
        log.debug("Virality score for post {} increased by {} to {}", postId, BOT_REPLY_POINTS, newScore);
    }

    /**
     * Update virality score when human likes a post
     */
    public void incrementViralityForHumanLike(Long postId) {
        String key = String.format(VIRALITY_KEY, postId);
        Long newScore = redisTemplate.opsForValue().increment(key, HUMAN_LIKE_POINTS);
        log.info("Virality score for post {} increased by {} to {}", postId, HUMAN_LIKE_POINTS, newScore);
    }

    /**
     * Update virality score when human comments
     */
    public void incrementViralityForHumanComment(Long postId) {
        String key = String.format(VIRALITY_KEY, postId);
        Long newScore = redisTemplate.opsForValue().increment(key, HUMAN_COMMENT_POINTS);
        log.info("Virality score for post {} increased by {} to {}", postId, HUMAN_COMMENT_POINTS, newScore);
    }

    /**
     * Get current virality score for a post
     */
    public Long getViralityScore(Long postId) {
        String key = String.format(VIRALITY_KEY, postId);
        Object value = redisTemplate.opsForValue().get(key);
        return value != null ? Long.parseLong(value.toString()) : 0L;
    }

    /**
     * Get current bot comment count for a post
     */
    public Long getBotCommentCount(Long postId) {
        String key = String.format(BOT_COUNT_KEY, postId);
        Object value = redisTemplate.opsForValue().get(key);
        return value != null ? Long.parseLong(value.toString()) : 0L;
    }
}
