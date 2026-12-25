package layoutfixture.content.post.core

import layoutfixture.content.post.persistence.PostEntity
import org.springframework.stereotype.Service

@Service
class PostService(
    val post: PostEntity,
)
