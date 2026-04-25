package com.april.internproject.service;


import com.april.internproject.entity.Post;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.TimeUnit;


@Service
@Slf4j
@RequiredArgsConstructor
public class Viralityservice {

    private final RedisTemplate<String, Object> redisTemplate;


    private static final String VIRALITY_KEY = "post:%d:virality_score";
    private static final String BOT_COUNT_KEY = "post:%d:bot_count";
    private static final String COOLDOWN_KEY = "cooldown:bot_%d:human_%d";


    private static final int BOT_REPLY_POINTS = 1;
    private static final int HUMAN_LIKE_POINTS = 20;
    private static final int HUMAN_COMMENT_POINTS = 50;


    private static final int MAX_BOT_REPLIES = 100;
    private static final int MAX_COMMENT_DEPTH = 20;
    private static final int COOLDOWN_MINUTES = 10;


    public void checkBotCommentGuardrails(Long postId, Long botId, Long humanAuthorId, int depthLevel) {
        log.debug("Checking guardrails for bot {} commenting on post {}", botId, postId);


        checkHorizontalCap(postId);


        checkVerticalCap(depthLevel);


        if (humanAuthorId != null) {
            checkCooldownCap(botId, humanAuthorId);
        }

        log.debug("All guardrails passed for bot {} on post {}", botId, postId);
    }


    private void checkHorizontalCap(Long postId) {
        String key = String.format(BOT_COUNT_KEY, postId);


        Long count = redisTemplate.opsForValue().increment(key);

        if (count == null || count > MAX_BOT_REPLIES) {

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


    private void checkVerticalCap(int depthLevel) {
        if (depthLevel > MAX_COMMENT_DEPTH) {
            log.warn("Vertical cap exceeded: depth {}", depthLevel);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Comment depth limit exceeded (max " + MAX_COMMENT_DEPTH + ")"
            );
        }
    }


    private void checkCooldownCap(Long botId, Long humanId) {
        String key = String.format(COOLDOWN_KEY, botId, humanId);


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


    public void incrementViralityForBotReply(Long postId) {
        String key = String.format(VIRALITY_KEY, postId);
        Long newScore = redisTemplate.opsForValue().increment(key, BOT_REPLY_POINTS);
        log.debug("Virality score for post {} increased by {} to {}", postId, BOT_REPLY_POINTS, newScore);
    }


    public void incrementViralityForHumanLike(Long postId) {
        String key = String.format(VIRALITY_KEY, postId);
        Long newScore = redisTemplate.opsForValue().increment(key, HUMAN_LIKE_POINTS);
        log.info("Virality score for post {} increased by {} to {}", postId, HUMAN_LIKE_POINTS, newScore);
    }


    public void incrementViralityForHumanComment(Long postId) {
        String key = String.format(VIRALITY_KEY, postId);
        Long newScore = redisTemplate.opsForValue().increment(key, HUMAN_COMMENT_POINTS);
        log.info("Virality score for post {} increased by {} to {}", postId, HUMAN_COMMENT_POINTS, newScore);
    }


    public Long getViralityScore(Long postId) {
        String key = String.format(VIRALITY_KEY, postId);
        Object value = redisTemplate.opsForValue().get(key);
        return value != null ? Long.parseLong(value.toString()) : 0L;
    }


    public Long getBotCommentCount(Long postId) {
        String key = String.format(BOT_COUNT_KEY, postId);
        Object value = redisTemplate.opsForValue().get(key);
        return value != null ? Long.parseLong(value.toString()) : 0L;
    }
}
