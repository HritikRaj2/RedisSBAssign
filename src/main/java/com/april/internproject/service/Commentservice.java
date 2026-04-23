package com.april.internproject.service;


import com.april.internproject.dto.Createcommentrequest;
import com.april.internproject.entity.Comment;
import com.april.internproject.entity.Post;
import com.april.internproject.repository.Botrepository;
import com.april.internproject.repository.Commentrepository;
import com.april.internproject.repository.Postrepository;
import com.april.internproject.repository.Userrepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Slf4j
@RequiredArgsConstructor
public class Commentservice {

    private final Commentrepository commentRepository;
    private final Postrepository postRepository;
    private final Userrepository userRepository;
    private final Botrepository botRepository;
    private final Viralityservice viralityService;
    private final Notificationservice notificationService;

    /**
     * Add a comment to a post
     *
     * WORKFLOW:
     * 1. Validate post and author exist
     * 2. Calculate comment depth
     * 3. Check Redis guardrails (for bot comments)
     * 4. Save comment to database
     * 5. Update virality score
     * 6. Send notification
     */
    @Transactional
    public Comment addComment(Long postId, Createcommentrequest request) {
        log.info("Adding comment by {} {} to post {}",
                request.getAuthorType(), request.getAuthorId(), postId);

        // 1. Validate post exists
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Post not found with ID: " + postId
                ));

        // 2. Validate author exists
        validateAuthor(request.getAuthorId(), request.getAuthorType());

        // 3. Calculate depth level
        int depthLevel = calculateDepthLevel(request.getParentCommentId());

        // 4. CHECK REDIS GUARDRAILS (only for bot comments)
        if (request.getAuthorType() == Post.AuthorType.BOT) {
            // Get the human author of the post for cooldown check
            Long humanAuthorId = post.getAuthorType() == Post.AuthorType.USER ?
                    post.getAuthorId() : null;

            // This will throw exception if any guardrail is violated
            viralityService.checkBotCommentGuardrails(
                    postId,
                    request.getAuthorId(),
                    humanAuthorId,
                    depthLevel
            );
        }

        // 5. Save comment to database (only if guardrails passed!)
        Comment comment = Comment.builder()
                .postId(postId)
                .parentCommentId(request.getParentCommentId())
                .authorId(request.getAuthorId())
                .authorType(request.getAuthorType())
                .content(request.getContent())
                .depthLevel(depthLevel)
                .createdAt(System.currentTimeMillis())
                .build();

        Comment savedComment = commentRepository.save(comment);
        log.info("Comment created with ID: {} at depth level {}",
                savedComment.getId(), depthLevel);

        // 6. Update virality score
        if (request.getAuthorType() == Post.AuthorType.BOT) {
            viralityService.incrementViralityForBotReply(postId);
        } else {
            viralityService.incrementViralityForHumanComment(postId);
        }

        // 7. Send notification if bot commented on user's post
        if (request.getAuthorType() == Post.AuthorType.BOT &&
                post.getAuthorType() == Post.AuthorType.USER) {

            String botName = botRepository.findById(request.getAuthorId())
                    .map(bot -> bot.getName())
                    .orElse("Unknown Bot");

            notificationService.notifyUserOfBotInteraction(
                    post.getAuthorId(),
                    botName,
                    "replied to your post"
            );
        }

        log.info("Comment processed successfully. Virality score: {}",
                viralityService.getViralityScore(postId));

        return savedComment;
    }

    /**
     * Calculate the depth level of a comment
     * - Top-level comment (no parent) = depth 0
     * - Reply to top-level = depth 1
     * - And so on...
     */
    private int calculateDepthLevel(Long parentCommentId) {
        if (parentCommentId == null) {
            return 0; // Top-level comment
        }

        Comment parentComment = commentRepository.findById(parentCommentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Parent comment not found with ID: " + parentCommentId
                ));

        return parentComment.getDepthLevel() + 1;
    }

    /**
     * Validate that the author exists in the database
     */
    private void validateAuthor(Long authorId, Post.AuthorType authorType) {
        if (authorType == Post.AuthorType.USER) {
            userRepository.findById(authorId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "User not found with ID: " + authorId
                    ));
        } else {
            botRepository.findById(authorId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Bot not found with ID: " + authorId
                    ));
        }
    }
}
