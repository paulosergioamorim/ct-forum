package br.edu.ctforum.content.post.internal

import br.edu.ctforum.content.ContentStatus
import jakarta.persistence.LockModeType
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface PostRepository : JpaRepository<Post, UUID> {
    /** Feed `new`, first page: ids are UUID v7, so `id DESC` is newest first (plan door 2). Backed by `post_category_new_idx`. */
    fun findByCategoryIdAndStatusOrderByIdDesc(
        categoryId: UUID,
        status: ContentStatus,
        page: Pageable,
    ): List<Post>

    fun findByCategoryIdAndStatusAndIdLessThanOrderByIdDesc(
        categoryId: UUID,
        status: ContentStatus,
        before: UUID,
        page: Pageable,
    ): List<Post>

    /** Feed `top`, first page: score then id, only posts created at or after [since] (criterion 21). Backed by `post_category_top_idx`. */
    @Query(
        """
            SELECT p FROM Post p
            WHERE p.categoryId = :category AND p.status = :status AND p.createdAt >= :since
            ORDER BY p.score DESC, p.id DESC
        """,
    )
    fun findTop(
        @Param("category") categoryId: UUID,
        @Param("status") status: ContentStatus,
        @Param("since") since: Instant,
        page: Pageable,
    ): List<Post>

    /** Feed `top` after the keyset `(score, id)` of the last item sent. */
    @Query(
        """
            SELECT p FROM Post p
            WHERE p.categoryId = :category AND p.status = :status AND p.createdAt >= :since
                AND (p.score < :score OR (p.score = :score AND p.id < :id))
            ORDER BY p.score DESC, p.id DESC
        """,
    )
    fun findTopAfter(
        @Param("category") categoryId: UUID,
        @Param("status") status: ContentStatus,
        @Param("since") since: Instant,
        @Param("score") score: Int,
        @Param("id") id: UUID,
        page: Pageable,
    ): List<Post>

    /** Feed `hot`, first page: `hot_rank` then id (AD-045). Backed by `post_category_hot_idx`. */
    @Query(
        """
            SELECT p FROM Post p
            WHERE p.categoryId = :category AND p.status = :status
            ORDER BY p.hotRank DESC, p.id DESC
        """,
    )
    fun findHot(
        @Param("category") categoryId: UUID,
        @Param("status") status: ContentStatus,
        page: Pageable,
    ): List<Post>

    /** Feed `hot` after the keyset `(hot_rank, id)` of the last item sent. */
    @Query(
        """
            SELECT p FROM Post p
            WHERE p.categoryId = :category AND p.status = :status
                AND (p.hotRank < :rank OR (p.hotRank = :rank AND p.id < :id))
            ORDER BY p.hotRank DESC, p.id DESC
        """,
    )
    fun findHotAfter(
        @Param("category") categoryId: UUID,
        @Param("status") status: ContentStatus,
        @Param("rank") rank: Double,
        @Param("id") id: UUID,
        page: Pageable,
    ): List<Post>

    /**
     * `[post id, count]` of the comments of each post in [postIds], in any state: the ones its tree shows. A read only
     * query on the table of `content.comment`, which `PostServiceImpl` cannot ask through `CommentService` without a
     * cycle between the two services (as AD-021 section 3 does for the table of `profile`).
     */
    @Query(value = "SELECT post_id, count(*) FROM comment WHERE post_id IN (:postIds) GROUP BY post_id", nativeQuery = true)
    fun countCommentsOf(
        @Param("postIds") postIds: Collection<UUID>,
    ): List<Array<Any>>

    /** The feed over every category, `new`, first page. */
    fun findByStatusOrderByIdDesc(
        status: ContentStatus,
        page: Pageable,
    ): List<Post>

    fun findByStatusAndIdLessThanOrderByIdDesc(
        status: ContentStatus,
        before: UUID,
        page: Pageable,
    ): List<Post>

    /** The feed over every category, `top`, first page. */
    @Query(
        """
            SELECT p FROM Post p
            WHERE p.status = :status AND p.createdAt >= :since
            ORDER BY p.score DESC, p.id DESC
        """,
    )
    fun findTopOfAll(
        @Param("status") status: ContentStatus,
        @Param("since") since: Instant,
        page: Pageable,
    ): List<Post>

    @Query(
        """
            SELECT p FROM Post p
            WHERE p.status = :status AND p.createdAt >= :since
                AND (p.score < :score OR (p.score = :score AND p.id < :id))
            ORDER BY p.score DESC, p.id DESC
        """,
    )
    fun findTopOfAllAfter(
        @Param("status") status: ContentStatus,
        @Param("since") since: Instant,
        @Param("score") score: Int,
        @Param("id") id: UUID,
        page: Pageable,
    ): List<Post>

    /** The feed over every category, `hot`, first page. */
    @Query("SELECT p FROM Post p WHERE p.status = :status ORDER BY p.hotRank DESC, p.id DESC")
    fun findHotOfAll(
        @Param("status") status: ContentStatus,
        page: Pageable,
    ): List<Post>

    @Query(
        """
            SELECT p FROM Post p
            WHERE p.status = :status AND (p.hotRank < :rank OR (p.hotRank = :rank AND p.id < :id))
            ORDER BY p.hotRank DESC, p.id DESC
        """,
    )
    fun findHotOfAllAfter(
        @Param("status") status: ContentStatus,
        @Param("rank") rank: Double,
        @Param("id") id: UUID,
        page: Pageable,
    ): List<Post>

    /** Every post of this author, in any state, oldest first. */
    fun findByAuthorSubOrderById(authorSub: UUID): List<Post>

    /**
     * The post with its row locked until commit: for a change that writes the entity, so it cannot undo a removal made
     * meanwhile, and two changes of its files do not mix.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Post p WHERE p.id = :id")
    fun findForUpdate(
        @Param("id") id: UUID,
    ): Post?

    /** Moderator removal as one conditional UPDATE (AD-012): 1 when it changed an `ACTIVE` row, 0 otherwise. */
    @Modifying
    @Query(
        value = "UPDATE post SET status = 'REMOVED_BY_MODERATOR', removed_at = :now WHERE id = :id AND status = 'ACTIVE'",
        nativeQuery = true,
    )
    fun markRemoved(
        @Param("id") id: UUID,
        @Param("now") now: Instant,
    ): Int

    /**
     * The posts of deleted accounts, or only those of [authorSub], that a moderator removed at [removedUpTo] or before
     * and that still hold their text. Whether an account is deleted is known by `profile`, hence the read only join with
     * its table (AD-021 section 3).
     */
    @Query(
        value = """
            SELECT p.id
            FROM post p
            JOIN user_profile u ON u.sub = p.author_sub
            WHERE u.deleted AND p.status = 'REMOVED_BY_MODERATOR' AND p.removed_at <= :removedUpTo AND p.title <> ''
                AND (CAST(:author AS uuid) IS NULL OR p.author_sub = CAST(:author AS uuid))
        """,
        nativeQuery = true,
    )
    fun findExpiredRemovalsOfDeletedAccounts(
        @Param("removedUpTo") removedUpTo: Instant,
        @Param("author") authorSub: UUID?,
    ): List<UUID>

    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE post SET title = '', body = '', body_text = '' WHERE id IN (:ids)", nativeQuery = true)
    fun eraseText(
        @Param("ids") ids: Collection<UUID>,
    ): Int

    /**
     * Full-text search (phase 2 door 1): `ACTIVE` posts whose generated `search_vector` matches the query, by
     * `ts_rank` then id, both descending, after the keyset `(rank, id)` of the last item sent. [category] may be
     * null. One statement; the first page passes `Double.MAX_VALUE` as [rank].
     */
    @Query(
        value = """
            SELECT s.id AS id, s.category_id AS categoryId, s.title AS title, s.author_sub AS authorSub,
                   s.score AS score, s.created_at AS createdAt, s.rank AS rank
            FROM (
                SELECT p.id, p.category_id, p.title, p.author_sub, p.score, p.created_at,
                       CAST(ts_rank(p.search_vector, q.query) AS float8) AS rank
                FROM post p, websearch_to_tsquery('portuguese_unaccent', :q) AS q(query)
                WHERE p.search_vector @@ q.query AND p.status = 'ACTIVE'
                    AND (CAST(:category AS uuid) IS NULL OR p.category_id = CAST(:category AS uuid))
            ) s
            WHERE s.rank < :rank OR (s.rank = :rank AND s.id < :id)
            ORDER BY s.rank DESC, s.id DESC
            LIMIT :limit
        """,
        nativeQuery = true,
    )
    fun search(
        @Param("q") q: String,
        @Param("category") categoryId: UUID?,
        @Param("rank") rank: Double,
        @Param("id") id: UUID,
        @Param("limit") limit: Int,
    ): List<SearchHit>

    /** The `ACTIVE` posts of these authors become deleted by them. */
    @Modifying
    @Query(
        value = "UPDATE post SET status = 'DELETED_BY_AUTHOR' WHERE author_sub IN (:authors) AND status = 'ACTIVE'",
        nativeQuery = true,
    )
    fun markDeletedOfAuthors(
        @Param("authors") authors: Collection<UUID>,
    ): Int

    /** Erases the words of the posts these authors deleted; `body_text` with `body` (AD-041), so no search finds them. */
    @Modifying
    @Query(
        value = """
            UPDATE post SET title = '', body = '', body_text = ''
            WHERE author_sub IN (:authors) AND status = 'DELETED_BY_AUTHOR'
        """,
        nativeQuery = true,
    )
    fun eraseDeletedTextOfAuthors(
        @Param("authors") authors: Collection<UUID>,
    ): Int

    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE post SET author_sub = :pseudonym WHERE author_sub = :sub", nativeQuery = true)
    fun reassign(
        @Param("sub") sub: UUID,
        @Param("pseudonym") pseudonym: UUID,
    ): Int
}

/** A row of [PostRepository.search]; the author is resolved by the service in one batch. */
interface SearchHit {
    val id: UUID
    val categoryId: UUID
    val title: String
    val authorSub: UUID
    val score: Int
    val createdAt: Instant
    val rank: Double
}
