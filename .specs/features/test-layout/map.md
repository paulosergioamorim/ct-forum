# Destino dos casos de teste

435 casos antes, 482 depois. Caminhos relativos a `br.edu.ctforum`; o nome do caso é o mesmo quando só a classe é indicada.

| Antes | Caso | Depois |
| --- | --- | --- |
| `architecture.EntityAssociationTest` | no entity has a Hibernate association unless an AD justifies it | `integration.architecture.EntityAssociationTest` |
| `architecture.EventContractTest` | every event has a sample | `integration.architecture.EventContractTest` |
| `architecture.EventContractTest` | every stored sample is still read as the same event | `integration.architecture.EventContractTest` |
| `architecture.EventPublisherArchitectureTest` | criterion 16 - only DomainEvents uses ApplicationEventPublisher | `architecture.EventPublisherArchitectureTest` |
| `architecture.EventPublisherArchitectureTest` | criterion 16 - the rule sees a class that uses it, so it is not vacuous | `architecture.EventPublisherArchitectureTest` |
| `architecture.ModularityTest` | module boundaries hold | `architecture.ModularityTest` |
| `architecture.SchemaValidationTest` | application fails to start when the database schema is missing | `integration.architecture.SchemaValidationTest` |
| `content.ContentPolicyEditWindowTest` | criteria 2 and 3 - 15 min 01 s is 422 edit_window_closed | `content.ContentPolicyTest.EditWindow` |
| `content.ContentPolicyEditWindowTest` | criterion 1 - 14 min 59 s and exactly 15 min 00 s are accepted | `content.ContentPolicyTest.EditWindow` |
| `content.ContentPolicyEditWindowTest` | criterion 4 - deleting is not bound by the window | `content.ContentPolicyTest.EditWindow` |
| `content.ContentPolicyEditWindowTest` | criterion 5 - a non author gets not_author even long after the window | `content.ContentPolicyTest.EditWindow` |
| `content.ContentPolicyEditWindowTest` | criterion 5 - removed content gets content_removed before the window | `content.ContentPolicyTest.EditWindow` |
| `content.ContentPolicyEditWindowTest` | criterion 6 - the window is one constant of 15 minutes | `content.ContentPolicyTest.EditWindow` |
| `content.ContentPolicyMentionTest` | criterion 17 - a mention is an at sign at the start or after a non nickname character, without case | `content.ContentPolicyTest.Mention` |
| `content.ContentPolicyMentionTest` | criterion 20 - the first ten users in order of appearance, repeats once, unknown names and the author out | `content.ContentPolicyTest.Mention` |
| `content.ContentPolicyMentionTest` | criterion 24 - an edit adds the nicknames the body did not have, without case, in the new order | `content.ContentPolicyTest.Mention` |
| `content.ContentPolicyMentionTest` | the person answered stays mentioned without taking one of the ten places | `content.ContentPolicyTest.Mention` |
| `content.ContentPolicyTest` | criterion 15 - authorship is checked before state | `content.ContentPolicyTest.Authorship` |
| `content.ContentPolicyTest` | criterion 15 - someone else gets 403 not_author | `content.ContentPolicyTest.Authorship` |
| `content.ContentPolicyTest` | criterion 15 and 17 - the author of an active item may change it | `content.ContentPolicyTest.Authorship` |
| `content.ContentPolicyTest` | criterion 16 - only an active item shows its title, body and author | `content.ContentPolicyTest.Authorship` |
| `content.ContentPolicyTest` | criterion 17 - the author of a deleted or removed item gets 409 content_removed | `content.ContentPolicyTest.Authorship` |
| `content.EditWindowTest` | criterion 1 - a post edited inside the window is accepted | `integration.content.post.PostServiceTest` |
| `content.EditWindowTest` | criterion 2 - a post edited after the window is 422 and unchanged, and an earlier edit does not extend it | `integration.content.post.PostServiceTest` |
| `content.EditWindowTest` | criterion 3 - comments follow the same window | `integration.content.comment.CommentServiceTest` |
| `content.EditWindowTest` | criterion 4 - deleting a two day old post or comment is 204 | `integration.content.post.PostServiceTest` · criterion 4 - deleting a two day old post is allowed; `integration.content.comment.CommentServiceTest` · criterion 4 - deleting a two day old comment is allowed |
| `content.EditWindowTest` | criterion 5 - not_author and content_removed come before the window | `integration.content.post.PostServiceTest` |
| `content.category.CategoryCourseTest` | criterion 25 - create and edit store the list, replace it, empty opens it and absent keeps it | `integration.content.category.CategoryServiceCourseTest` |
| `content.category.CategoryCourseTest` | criterion 26 - an unknown course is 404 and nothing is written | `integration.content.category.CategoryServiceCourseTest` |
| `content.category.CategoryCourseTest` | criterion 27 - a student of an allowed course posts, comments and votes | `integration.content.category.CategoryServiceCourseTest` |
| `content.category.CategoryCourseTest` | criterion 28 - another course or none is 403 course_not_allowed on post, comment and both votes, and nothing is stored | `integration.content.category.CategoryServiceCourseTest` |
| `content.category.CategoryCourseTest` | criterion 29 - a moderator and an admin write in a restricted category without a course | `integration.content.category.CategoryControllerCourseTest` |
| `content.category.CategoryCourseTest` | criterion 30 and 31 - the author edits and deletes after changing course and everyone reads | `integration.content.category.CategoryServiceCourseTest` |
| `content.category.CategoryCourseTest` | criterion 32 - listing categories costs the same statements for 1 and for 6 restricted categories | `integration.content.category.CategoryServiceCourseTest` |
| `content.category.CategoryCourseTest` | criterion 32 - writing in a restricted category reads the course with one profile lookup | `integration.content.category.CategoryServiceCourseTest` |
| `content.category.CategoryCourseTest` | criterion 33 - a banned user gets user_banned, not course_not_allowed | `integration.content.category.CategoryControllerCourseTest` |
| `content.category.CategoryTest` | criterion 4 - a missing name or slug, or an empty body, is validation_failed | `integration.content.category.CategoryControllerTest` |
| `content.category.CategoryTest` | criterion 4 - admin creates a category with a UUID v7 id and an absent description becomes empty | `integration.content.category.CategoryControllerTest` |
| `content.category.CategoryTest` | criterion 4 - description is 0 to 300 characters | `integration.content.category.CategoryControllerTest` |
| `content.category.CategoryTest` | criterion 4 - name is 3 to 60 characters after trim | `integration.content.category.CategoryControllerTest` |
| `content.category.CategoryTest` | criterion 4 - slug is lowercase words joined by single hyphens, 3 to 60 characters | `integration.content.category.CategoryControllerTest` |
| `content.category.CategoryTest` | criterion 5 - student and moderator get 403 forbidden on POST and PATCH, no token gets 401 | `integration.content.category.CategoryControllerTest` |
| `content.category.CategoryTest` | criterion 6 - PATCH to the own name is 200 even with other case, to another name is 409 | `integration.content.category.CategoryServiceTest` |
| `content.category.CategoryTest` | criterion 6 - a name that differs only by case is category_name_taken | `integration.content.category.CategoryServiceTest` |
| `content.category.CategoryTest` | criterion 6 - an existing slug is category_slug_taken, and the name is checked first | `integration.content.category.CategoryServiceTest` |
| `content.category.CategoryTest` | criterion 7 - PATCH changes name and description and keeps the slug even when the body has one | `integration.content.category.CategoryControllerTest` |
| `content.category.CategoryTest` | criterion 7 - a field left out of the PATCH stays as it was, and the limits of the create apply | `integration.content.category.CategoryControllerTest` |
| `content.category.CategoryTest` | criterion 7 - an unknown category is 404 category_not_found | `integration.content.category.CategoryServiceTest` |
| `content.category.CategoryTest` | criterion 8 - any logged in user lists categories by name ignoring case, and gets an empty list when none | `integration.content.category.CategoryControllerTest` |
| `content.category.CategoryTest` | criterion 9 - the admin ping route is gone and answers 404 not_found | `integration.content.category.CategoryControllerTest` |
| `content.category.ContentPolicyCourseTest` | criterion 27 - a course in the list is accepted, also when the list has several | `content.ContentPolicyTest.CourseRestriction` |
| `content.category.ContentPolicyCourseTest` | criterion 28 - an empty list is an open category, with or without a course | `content.ContentPolicyTest.CourseRestriction` |
| `content.category.ContentPolicyCourseTest` | criterion 28 - no course or a course outside the list is 403 course_not_allowed | `content.ContentPolicyTest.CourseRestriction` |
| `content.category.ContentPolicyCourseTest` | criterion 29 - staff skip the check | `content.ContentPolicyTest.CourseRestriction` |
| `content.comment.CommentTest` | criterion 24 - a reply has the depth of its parent plus one and keeps the root of the tree | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 24 - a user who never called me comments on a post and gets the full Comment shape at depth 1 | `integration.content.comment.CommentControllerTest` |
| `content.comment.CommentTest` | criterion 24 - ids of comments follow creation order, which the cursor relies on | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 24 - no token is 401 and a banned user gets user_banned before validation | `integration.content.comment.CommentControllerTest` |
| `content.comment.CommentTest` | criterion 25 - body is 1 to 5000 characters after trim | `integration.content.comment.CommentControllerTest` |
| `content.comment.CommentTest` | criterion 26 - a parent at level 5 gives depth 6, a parent at level 6 gives 422 max_depth_exceeded | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 26 - a parent of another post is 404 comment_not_found and nothing is stored | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 26 - a parent that does not exist is 404 comment_not_found | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 27 - a deleted or removed parent is 409 content_removed, an active one is fine | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 27 - a deleted or removed post is 409 content_removed | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 27 - an unknown post is 404 post_not_found | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 28 - 25 roots with limit 20 give 20 then 5, without repeating or skipping | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 28 - a page that ends exactly on the last root has no next cursor | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 28 - a post without comments gives an empty page, an unknown post is 404 | `integration.content.comment.CommentControllerTest` |
| `content.comment.CommentTest` | criterion 28 - a tampered cursor is 400 invalid_cursor | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 28 - limit must be between 1 and 50 | `integration.content.comment.CommentControllerTest` |
| `content.comment.CommentTest` | criterion 28 - only the comments of the asked post are listed | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 28 - roots come oldest first, each with its whole subtree oldest first, with author nicknames | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 29 - a deleted or removed comment keeps its place, replies and score with no body or author | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 29 - a placeholder root also keeps its replies | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 30 - a comment that is not active is 409 content_removed for its author, on edit and delete | `integration.content.comment.CommentServiceTest` |
| `content.comment.CommentTest` | criterion 30 - an edit body follows the same 1 to 5000 rule | `integration.content.comment.CommentControllerTest` |
| `content.comment.CommentTest` | criterion 30 - an unknown id is 404 comment_not_found and a banned author gets user_banned | `integration.content.comment.CommentControllerTest` |
| `content.comment.CommentTest` | criterion 30 - someone else, a moderator and an admin get 403 not_author on edit and delete | `integration.content.comment.CommentControllerTest` |
| `content.comment.CommentTest` | criterion 30 - the author deletes with 204 and the comment becomes DELETED_BY_AUTHOR but stays in the tree | `integration.content.comment.CommentControllerTest` |
| `content.comment.CommentTest` | criterion 30 - the author edits the body and editedAt is filled | `integration.content.comment.CommentControllerTest` |
| `content.comment.CommentVoteTest` | criterion 38 - 20 users voting 1 at the same time give score 20 and 20 rows | `integration.content.comment.CommentVoteServiceTest` |
| `content.comment.CommentVoteTest` | criterion 38 - a banned user gets user_banned on put and delete, ahead of validation | `integration.content.comment.CommentVoteControllerTest` |
| `content.comment.CommentVoteTest` | criterion 38 - a deleted or removed comment is 409 content_removed on put and delete | `integration.content.comment.CommentVoteServiceTest` |
| `content.comment.CommentVoteTest` | criterion 38 - a value other than 1 or -1 is 400 validation_failed and changes nothing | `integration.content.comment.CommentVoteControllerTest` |
| `content.comment.CommentVoteTest` | criterion 38 - an unknown comment is 404 comment_not_found on put and delete, and no token is 401 | `integration.content.comment.CommentVoteControllerTest` |
| `content.comment.CommentVoteTest` | criterion 38 - delete without a vote answers 200 and leaves the score as the other votes made it | `integration.content.comment.CommentVoteServiceTest` |
| `content.comment.CommentVoteTest` | criterion 38 - deleting or removing a comment keeps its votes and score, and it stays in the tree | `integration.content.comment.CommentVoteServiceTest` |
| `content.comment.CommentVoteTest` | criterion 38 - the author may vote on their own comment | `integration.content.comment.CommentVoteServiceTest` |
| `content.comment.CommentVoteTest` | criterion 38 - the comment list shows the sum of the votes and the myVote of whoever reads, replies included | `integration.content.comment.CommentVoteServiceTest` |
| `content.comment.CommentVoteTest` | criterion 38 - the first vote counts, a different value moves the score by 2, the same value changes nothing | `integration.content.comment.CommentVoteServiceTest` |
| `content.comment.CommentVoteTest` | criterion 38 - the same user sending 1 and -1 at the same time ends with one row and a matching score | `integration.content.comment.CommentVoteServiceTest` |
| `content.comment.CommentVoteTest` | criterion 38 - the vote is in the response of PATCH and of a new comment is 0 | `integration.content.comment.CommentVoteServiceTest` |
| `content.comment.CommentVoteTest` | criterion 38 - votes of different users add up and a vote of -1 first gives -1 | `integration.content.comment.CommentVoteServiceTest` |
| `content.comment.ContentPolicyCommentTest` | criterion 24 - a comment under a post is at depth 1 | `content.ContentPolicyTest.CommentRules` |
| `content.comment.ContentPolicyCommentTest` | criterion 26 - a parent at level 6 gives 422 max_depth_exceeded | `content.ContentPolicyTest.CommentRules` |
| `content.comment.ContentPolicyCommentTest` | criterion 26 - a reply is one deeper than its parent, a parent at level 5 gives 6 | `content.ContentPolicyTest.CommentRules` |
| `content.comment.ContentPolicyCommentTest` | criterion 27 - only an active post or parent accepts replies | `content.ContentPolicyTest.CommentRules` |
| `content.markdown.MarkdownAcceptTest` | HTML and an image in the same body answer html_not_allowed | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | a body whose tables ask for too many cells is refused, and a stored one is still read | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | criterion 12 - a Markdown image is refused, whatever its address | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | criterion 13 - the address of another scheme is removed and the text kept | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | criterion 14 - http, https, mailto and relative addresses are kept | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | criterion 15 - a link in code is stored as sent | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | criterion 16 - only the address leaves, wherever the link is | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | criterion 17 - what a removal forms is cleaned or refused | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | criterion 26 - a bare address of another scheme is refused, written as such or left by a removal | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | criterion 7 - HTML outside code is refused | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | criterion 8 - HTML inside code is stored as sent | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownAcceptTest` | criterion 9 - a less than sign that forms no HTML is accepted | `content.markdown.MarkdownAcceptTest` |
| `content.markdown.MarkdownFuzzTest` | what is accepted has nothing forbidden, only lost characters and reads the same again | `content.markdown.MarkdownFuzzTest` |
| `content.markdown.MarkdownMentionNotificationTest` | criteria 1 and 2 - a mention in code tells nobody, one in the text is told | `integration.notification.NotificationListenerMentionTest` |
| `content.markdown.MarkdownMentionNotificationTest` | criterion 4 - taking a mention out of code tells, putting it in bold does not tell again | `integration.notification.NotificationListenerMentionTest` |
| `content.markdown.MarkdownMentionNotificationTest` | criterion 6 - the first line keeps its indentation, on create and on edit | `integration.content.post.PostControllerMarkdownTest` |
| `content.markdown.MarkdownMentionTest` | a body nested thousands of levels deep is read | `content.markdown.MarkdownMentionTest` |
| `content.markdown.MarkdownMentionTest` | criterion 1 - code mentions nobody | `content.markdown.MarkdownMentionTest` |
| `content.markdown.MarkdownMentionTest` | criterion 2 - displayed text mentions | `content.markdown.MarkdownMentionTest` |
| `content.markdown.MarkdownMentionTest` | criterion 3 - what is not displayed text mentions nobody | `content.markdown.MarkdownMentionTest` |
| `content.markdown.MarkdownMentionTest` | criterion 4 - an edit adds what the displayed text did not have | `content.markdown.MarkdownMentionTest` |
| `content.markdown.MarkdownMentionTest` | criterion 5 - boundary, case and the cap hold over the displayed text | `content.markdown.MarkdownMentionTest` |
| `content.markdown.MarkdownMentionTest` | criterion 6 - only the blank lines at the start and the space at the end are removed | `content.markdown.MarkdownMentionTest` |
| `content.markdown.MarkdownPlainTextTest` | criterion 19 - no Markdown and no link address, blocks separated by one space | `content.markdown.MarkdownPlainTextTest` |
| `content.markdown.MarkdownPlainTextTest` | criterion 20 - the content of code stays | `content.markdown.MarkdownPlainTextTest` |
| `content.markdown.MarkdownPlainTextTest` | criterion 21 - the cut keeps at most 200 characters and no half character | `content.markdown.MarkdownPlainTextTest` |
| `content.markdown.MarkdownPreviewTest` | criteria 19 and 20 - both lists show the text without markup | `integration.content.markdown.MarkdownPreviewTest` |
| `content.markdown.MarkdownPreviewTest` | criterion 21 - the limits count the text, after the markup is gone | `integration.content.markdown.MarkdownPreviewTest` |
| `content.markdown.MarkdownSearchMigrationTest` | existing posts are filled with the reading of the application | `integration.content.markdown.MarkdownSearchMigrationTest` |
| `content.markdown.MarkdownSearchTest` | criterion 22 - a term only in a link address finds nothing | `integration.content.post.PostServiceSearchTest` |
| `content.markdown.MarkdownSearchTest` | criterion 23 - a term in the displayed text or in code finds the post, without accents | `integration.content.post.PostServiceSearchTest` |
| `content.markdown.MarkdownSearchTest` | criterion 25 - an edit moves the search to the new text | `integration.content.post.PostServiceSearchTest` |
| `content.markdown.MarkdownWriteTest` | a table with too many cells is 400, and one already stored does not break the notifications | `integration.notification.NotificationListenerMentionTest` |
| `content.markdown.MarkdownWriteTest` | criteria 13 and 16 - the response and the row have the body without the address | `integration.content.post.PostServiceMarkdownTest` · criteria 13 and 16 - the response and the row of a post have the body without the address; `integration.content.comment.CommentServiceMarkdownTest` · criteria 13 and 16 - the response and the row of a comment have the body without the address |
| `content.markdown.MarkdownWriteTest` | criterion 10 - authorship, state and window are answered before the HTML | `integration.content.post.PostServiceMarkdownTest` · criterion 10 - authorship, state and window of a post are answered before the HTML; `integration.content.comment.CommentServiceMarkdownTest` · criterion 10 - authorship, state and window of a comment are answered before the HTML |
| `content.markdown.MarkdownWriteTest` | criterion 11 - the title of an old post with HTML or an image is edited alone | `integration.content.post.PostServiceMarkdownTest` |
| `content.markdown.MarkdownWriteTest` | criterion 12 - an image is refused, nothing is stored or published | `integration.content.post.PostServiceMarkdownTest` · criterion 12 - an image is refused in a post, nothing is stored or published; `integration.content.comment.CommentServiceMarkdownTest` · criterion 12 - an image is refused in a comment, nothing is stored or published |
| `content.markdown.MarkdownWriteTest` | criterion 18 - a comment left empty is 400, a post may be left empty | `integration.content.post.PostServiceMarkdownTest` · criterion 18 - a post may be left empty; `integration.content.comment.CommentServiceMarkdownTest` · criterion 18 - a comment left empty is 400 |
| `content.markdown.MarkdownWriteTest` | criterion 26 - a bare address of another scheme is 400, nothing is stored or published | `integration.content.post.PostServiceMarkdownTest` · criterion 26 - a bare address of another scheme is refused in a post, nothing is stored or published; `integration.content.comment.CommentServiceMarkdownTest` · criterion 26 - a bare address of another scheme is refused in a comment, nothing is stored or published |
| `content.markdown.MarkdownWriteTest` | criterion 7 - HTML is refused on create and edit, nothing is stored or published | `integration.content.post.PostServiceMarkdownTest` · criterion 7 - HTML is refused on create and edit of a post, nothing is stored or published; `integration.content.comment.CommentServiceMarkdownTest` · criterion 7 - HTML is refused on create and edit of a comment, nothing is stored or published |
| `content.markdown.MarkdownWriteTest` | criterion 8 - HTML in code is stored as sent | `integration.content.post.PostServiceMarkdownTest` · criterion 8 - HTML in code is stored as sent in a post; `integration.content.comment.CommentServiceMarkdownTest` · criterion 8 - HTML in code is stored as sent in a comment |
| `content.post.FeedHotTest` | criteria 2 and 3 - a negative score sinks, and -1, 0 and 1 tie with the newest id first | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criteria 8 and 9 - 45 posts with limit 20 give pages of 20, 20 and 5, ties across the boundaries | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 1 - at the same age the higher score comes first | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 1 - hot_rank is the signed log of the score plus days since 2026 | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 1 - one day weighs as much as ten times the score | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 1 - two days outweigh a score of 50 | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 10 - cursors of new and top, and any other text, are invalid_cursor on hot | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 11 - a hot cursor on new or top is invalid_cursor | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 12 - a hot page of 20 posts by 20 authors costs the same statements as a page of 1 | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 4 - votes made through the API drive the order | `integration.content.post.PostServiceFeedHotTest` · criterion 4 - votes cast through the service drive the order |
| `content.post.FeedHotTest` | criterion 5 - period does not change the hot feed | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 6 - a bad period or limit is validation_failed | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 7 - later pages leave out removed, deleted and other categories' posts | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 7 - only active posts of the category are listed | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedHotTest` | criterion 9 - an empty category has no items and no cursor | `integration.content.post.PostServiceFeedHotTest` |
| `content.post.FeedNewTest` | criterion 18 - a category without posts gives empty items and a null cursor | `integration.content.post.PostServiceFeedNewTest` |
| `content.post.FeedNewTest` | criterion 18 - an unknown category is 404 category_not_found and no token is 401 | `integration.content.post.PostControllerTest` |
| `content.post.FeedNewTest` | criterion 18 - the feed shows only the posts of its own category | `integration.content.post.PostServiceFeedNewTest` |
| `content.post.FeedNewTest` | criterion 18 - without parameters the feed has up to 20 PostSummary, newest first, and no body | `integration.content.post.PostControllerTest` |
| `content.post.FeedNewTest` | criterion 19 - limit between 1 and 50 is accepted, outside it is 400 validation_failed | `integration.content.post.PostControllerTest` |
| `content.post.FeedNewTest` | criterion 19 - sort must be new or top, period must be day, week, month or all | `integration.content.post.PostControllerTest` |
| `content.post.FeedNewTest` | criterion 20 - 45 posts with limit 20 give pages of 20, 20 and 5 and a post created between pages does not repeat | `integration.content.post.PostServiceFeedNewTest` |
| `content.post.FeedNewTest` | criterion 20 - a deletion between pages does not make the next page repeat or skip | `integration.content.post.PostServiceFeedNewTest` |
| `content.post.FeedNewTest` | criterion 20 - a list that fits exactly in one page has no next cursor | `integration.content.post.PostServiceFeedNewTest` |
| `content.post.FeedNewTest` | criterion 20 - a tampered cursor is 400 invalid_cursor | `integration.content.post.PostServiceFeedNewTest` |
| `content.post.FeedNewTest` | criterion 22 - deleted and removed posts are left out of the feed and do not shrink a page | `integration.content.post.PostServiceFeedNewTest` |
| `content.post.FeedNewTest` | criterion 23 - a page of 20 posts by 20 authors costs the same statements as a page of 1 | `integration.content.post.PostServiceFeedNewTest` |
| `content.post.FeedNewTest` | criterion 23 - each item carries the nickname of its author and the myVote of whoever reads | `integration.content.post.PostServiceFeedNewTest` |
| `content.post.FeedTopTest` | criterion 20 - a new-shaped cursor on top, and a top-shaped cursor on new, are invalid_cursor | `integration.content.post.PostServiceFeedTopTest` |
| `content.post.FeedTopTest` | criterion 20 - top pages by score and id without repeating or skipping, ties included | `integration.content.post.PostServiceFeedTopTest` |
| `content.post.FeedTopTest` | criterion 21 - a post 7 days and 1 minute old is out of week and inside month | `integration.content.post.PostServiceFeedTopTest` |
| `content.post.FeedTopTest` | criterion 21 - day keeps the last 24 hours only, all keeps everything | `integration.content.post.PostServiceFeedTopTest` |
| `content.post.FeedTopTest` | criterion 21 - deleted and removed posts are left out of top | `integration.content.post.PostServiceFeedTopTest` |
| `content.post.FeedTopTest` | criterion 21 - the default period is a week | `integration.content.post.PostServiceFeedTopTest` · criterion 21 - the week period keeps the last seven days; `integration.content.post.PostControllerTest` · a top feed without period covers one week |
| `content.post.FeedTopTest` | criterion 21 - top orders by score descending and, on a tie, the newest first | `integration.content.post.PostServiceFeedTopTest` |
| `content.post.FeedTopTest` | criterion 21 - votes made through the API drive the order | `integration.content.post.PostServiceFeedTopTest` · criterion 21 - votes cast through the service drive the order |
| `content.post.FeedTopTest` | criterion 23 - a top page of 20 posts by 20 authors costs the same statements as a page of 1 | `integration.content.post.PostServiceFeedTopTest` |
| `content.post.PostTest` | criterion 10 - a banned user cannot publish and gets user_banned before validation | `integration.content.post.PostControllerTest` |
| `content.post.PostTest` | criterion 10 - a user who never called me publishes a post and gets the full Post shape | `integration.content.post.PostControllerTest` |
| `content.post.PostTest` | criterion 10 - ids of posts follow creation order, which the cursor of the feed relies on | `integration.content.post.PostServiceTest` |
| `content.post.PostTest` | criterion 10 - no token is 401 | `integration.content.post.PostControllerTest` |
| `content.post.PostTest` | criterion 11 - body is at most 10000 characters and an absent body becomes empty | `integration.content.post.PostControllerTest` |
| `content.post.PostTest` | criterion 11 - title is 3 to 150 characters after trim | `integration.content.post.PostControllerTest` |
| `content.post.PostTest` | criterion 12 - an unknown category is 404 category_not_found | `integration.content.post.PostServiceTest` |
| `content.post.PostTest` | criterion 13 - any logged in user reads a post, an unknown id is 404 post_not_found | `integration.content.post.PostControllerTest` |
| `content.post.PostTest` | criterion 14 - a failed edit leaves editedAt empty | `integration.content.post.PostServiceTest` |
| `content.post.PostTest` | criterion 14 - editing an unknown post is 404 post_not_found | `integration.content.post.PostServiceTest` |
| `content.post.PostTest` | criterion 14 - the author edits title and body and editedAt is filled | `integration.content.post.PostServiceTest` |
| `content.post.PostTest` | criterion 14 - the limits of criterion 11 hold on edit, and a body with neither field is 400 | `integration.content.post.PostControllerTest` |
| `content.post.PostTest` | criterion 15 - anyone but the author gets 403 not_author on edit and delete, moderator and admin included | `integration.content.post.PostControllerTest` |
| `content.post.PostTest` | criterion 16 - delete answers 204 and the post becomes a placeholder | `integration.content.post.PostServiceTest` |
| `content.post.PostTest` | criterion 17 - deleting twice keeps the first state and does not touch editedAt | `integration.content.post.PostServiceTest` |
| `content.post.PostTest` | criterion 17 - editing or deleting a deleted or removed post is 409 content_removed | `integration.content.post.PostServiceTest` |
| `content.post.PostVoteTest` | criterion 31 - a first vote of -1 gives score -1, and votes of different users add up | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 31 - the first vote counts, a different value moves the score by 2, the same value changes nothing | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 32 - delete of a negative vote raises the score back | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 32 - delete without a vote answers 200 and leaves the score as the other votes made it | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 33 - a banned user gets user_banned on put and delete, ahead of validation | `integration.content.post.PostVoteControllerTest` |
| `content.post.PostVoteTest` | criterion 33 - a deleted or removed post is 409 content_removed on put and delete | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 33 - a value other than 1 or -1 is 400 validation_failed and changes nothing | `integration.content.post.PostVoteControllerTest` |
| `content.post.PostVoteTest` | criterion 33 - an unknown post is 404 post_not_found on put and delete | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 33 - no token is 401 | `integration.content.post.PostVoteControllerTest` |
| `content.post.PostVoteTest` | criterion 34 - the author may vote on their own post | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 35 - GET post shows the sum of the votes and the myVote of whoever reads | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 35 - the vote is in the response of PATCH for the author who voted | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 36 - 20 users flipping and removing votes at the same time keep score equal to the sum | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 36 - 20 users voting 1 at the same time give score 20 and 20 rows | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 36 - the same user sending 1 and -1 at the same time ends with one row and a matching score | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 36 - the same user sending the same vote 10 times at the same time counts once | `integration.content.post.PostVoteServiceTest` |
| `content.post.PostVoteTest` | criterion 37 - deleting or removing a post keeps its votes and score | `integration.content.post.PostVoteServiceTest` |
| `content.post.SearchTest` | criterion 10 - an edit moves the post to its new text at once | `integration.content.post.PostServiceSearchTest` |
| `content.post.SearchTest` | criterion 11 - q is 2 to 100 characters after trim | `integration.content.post.PostServiceSearchTest` |
| `content.post.SearchTest` | criterion 12 - pages follow the cursor without repeating or skipping, limit is 1 to 50 | `integration.content.post.PostServiceSearchTest` |
| `content.post.SearchTest` | criterion 13 - no match is 200 with an empty page | `integration.content.post.PostServiceSearchTest` |
| `content.post.SearchTest` | criterion 14 - a page of 20 posts by 20 authors costs the same statements as a page of 1 | `integration.content.post.PostServiceSearchTest` |
| `content.post.SearchTest` | criterion 15 - no token is 401 | `integration.content.post.PostControllerTest` |
| `content.post.SearchTest` | criterion 7 - a match in the body counts, more relevant first, ties by id descending | `integration.content.post.PostServiceSearchTest` |
| `content.post.SearchTest` | criterion 7 - a word only in the body finds the post | `integration.content.post.PostServiceSearchTest` |
| `content.post.SearchTest` | criterion 7 - accents do not matter, in either direction | `integration.content.post.PostServiceSearchTest` |
| `content.post.SearchTest` | criterion 7 - stems match, other words do not, and the hit has the documented shape | `integration.content.post.PostServiceSearchTest` |
| `content.post.SearchTest` | criterion 8 - categoryId filters and an unknown category is 404 | `integration.content.post.PostServiceSearchTest` |
| `content.post.SearchTest` | criterion 9 - deleted and removed posts are out, posts of a banned author stay | `integration.content.post.PostServiceSearchTest` |
| `moderation.BanTest` | a ban route without a token is 401 | `integration.moderation.ModerationControllerTest` |
| `moderation.BanTest` | criterion 39 - a moderator bans a student, me shows banned and the action records who, whom and why | `integration.moderation.ModerationControllerTest` |
| `moderation.BanTest` | criterion 39 - an admin can ban too | `integration.moderation.ModerationServiceTest` |
| `moderation.BanTest` | criterion 39 - reason lengths count after trim, 2 and 301 fail, 3 and 300 pass | `integration.moderation.ModerationControllerTest` |
| `moderation.BanTest` | criterion 40 - a student cannot ban and nothing changes | `integration.moderation.ModerationControllerTest` |
| `moderation.BanTest` | criterion 40 - a sub without a profile is 404 user_not_found | `integration.moderation.ModerationServiceTest` |
| `moderation.BanTest` | criterion 40 - banning yourself is 422 cannot_ban_self | `integration.moderation.ModerationServiceTest` |
| `moderation.BanTest` | criterion 41 - banning an already banned user is 204 with no second action | `integration.moderation.ModerationServiceTest` |
| `moderation.BanTest` | criterion 42 - unbanning someone who is not banned is 204 with no action | `integration.moderation.ModerationServiceTest` |
| `moderation.BanTest` | criterion 42 and 44 - unban is 204, banned false, one UNBAN action, and writes work again | `integration.moderation.ModerationControllerTest` |
| `moderation.BanTest` | criterion 43 - a banned moderator cannot ban or unban | `integration.moderation.ModerationControllerTest` |
| `moderation.ModerationPolicyTest` | criterion 40 - banning someone else is allowed | `moderation.ModerationPolicyTest` |
| `moderation.ModerationPolicyTest` | criterion 40 - banning yourself is cannot_ban_self with 422 | `moderation.ModerationPolicyTest` |
| `moderation.RemovalTest` | criterion 45 - a moderator or an admin removes a post, it becomes a placeholder and leaves the feed | `integration.moderation.ModerationServiceTest` |
| `moderation.RemovalTest` | criterion 45 - the reason is 3 to 300 characters after trim, and a bad one removes nothing | `integration.moderation.ModerationControllerTest` |
| `moderation.RemovalTest` | criterion 46 - a removed comment keeps its place, its replies, its votes and its score | `integration.moderation.ModerationServiceTest` |
| `moderation.RemovalTest` | criterion 47 - a student gets 403 forbidden, no token 401, and nothing is removed | `integration.moderation.ModerationControllerTest` |
| `moderation.RemovalTest` | criterion 47 - an unknown target is 404 and an item that is already gone is 409, without a second action | `integration.moderation.ModerationServiceTest` |
| `moderation.RemovalTest` | criterion 47 - two moderators removing the same post at once change it once and record one action | `integration.moderation.ModerationServiceTest` |
| `moderation.RemovalTest` | criterion 48 - no response of the API carries the reason of a removal or of a ban | `integration.moderation.ModerationControllerTest` |
| `moderation.ReportPolicyTest` | criterion 34 - someone else may report active content | `moderation.ReportPolicyTest` |
| `moderation.ReportPolicyTest` | criterion 37 - a repeated report is 409 already_reported | `moderation.ReportPolicyTest` |
| `moderation.ReportPolicyTest` | criterion 38 - authorship is checked before the state | `moderation.ReportPolicyTest` |
| `moderation.ReportPolicyTest` | criterion 38 - the author gets 403 cannot_report_own | `moderation.ReportPolicyTest` |
| `moderation.ReportPolicyTest` | criterion 39 - deleted or removed content gets 409 content_removed | `moderation.ReportPolicyTest` |
| `moderation.ReportPolicyTest` | criterion 49 and 50 - ACTIONED needs a reason of 3 to 300 characters, DISMISSED ignores it | `moderation.ReportPolicyTest` |
| `moderation.ReportPolicyTest` | criterion 51 - only an OPEN case can be resolved | `moderation.ReportPolicyTest` |
| `moderation.ReportPolicyTest` | criterion 52 - an unknown case is 404 report_not_found | `moderation.ReportPolicyTest` |
| `moderation.ReportQueueTest` | criterion 44 - a comment is a case of its own kind | `integration.moderation.ReportQueueServiceTest` |
| `moderation.ReportQueueTest` | criterion 44 - a tie in the count is broken by id descending | `integration.moderation.ReportQueueServiceTest` |
| `moderation.ReportQueueTest` | criterion 44 - open cases come one per target, most reported first, with reasons and dates | `integration.moderation.ReportQueueServiceTest` |
| `moderation.ReportQueueTest` | criterion 45 - the preview is null once the target is deleted or removed | `integration.moderation.ReportQueueServiceTest` |
| `moderation.ReportQueueTest` | criterion 45 - the preview is the title and the first 200 characters of the body, without author or reporters | `integration.moderation.ReportQueueControllerTest` |
| `moderation.ReportQueueTest` | criterion 46 - an unknown status is 400 | `integration.moderation.ReportQueueServiceTest` |
| `moderation.ReportQueueTest` | criterion 46 - resolved cases come newest first with resolution and resolvedAt, and are not open | `integration.moderation.ReportQueueServiceTest` |
| `moderation.ReportQueueTest` | criterion 47 - limit bounds and malformed cursors | `integration.moderation.ReportQueueControllerTest` |
| `moderation.ReportQueueTest` | criterion 47 - pages continue by cursor without repeating or skipping | `integration.moderation.ReportQueueServiceTest` |
| `moderation.ReportQueueTest` | criterion 47 - resolved pages continue by cursor too | `integration.moderation.ReportQueueServiceTest` |
| `moderation.ReportQueueTest` | criterion 48 - DISMISSED closes the case, leaves the content alone and ignores the reason | `integration.moderation.ReportQueueServiceResolutionTest` |
| `moderation.ReportQueueTest` | criterion 49 - ACTIONED removes a post and a comment, records the action with the reason and closes the case | `integration.moderation.ReportQueueServiceResolutionTest` |
| `moderation.ReportQueueTest` | criterion 50 - a bad outcome or an ACTIONED without a valid reason is 400 and changes nothing | `integration.moderation.ReportQueueControllerTest` |
| `moderation.ReportQueueTest` | criterion 51 - resolving a resolved case is 409 and records nothing more | `integration.moderation.ReportQueueServiceResolutionTest` |
| `moderation.ReportQueueTest` | criterion 51 - two simultaneous dismissals are accepted once | `integration.moderation.ReportQueueServiceResolutionTest` |
| `moderation.ReportQueueTest` | criterion 51 - two simultaneous resolutions are accepted once and record one action | `integration.moderation.ReportQueueServiceResolutionTest` |
| `moderation.ReportQueueTest` | criterion 52 - an unknown case is 404 report_not_found | `integration.moderation.ReportQueueServiceResolutionTest` |
| `moderation.ReportQueueTest` | criterion 53 - ACTIONED on a target that is no longer active is 409 and the case stays open, DISMISSED still works | `integration.moderation.ReportQueueServiceResolutionTest` |
| `moderation.ReportQueueTest` | criterion 54 - a student gets 403 forbidden on every queue route and no token is 401 | `integration.moderation.ReportQueueControllerTest` |
| `moderation.ReportQueueTest` | criterion 54 - an admin reads and resolves too | `integration.moderation.ReportQueueControllerTest` |
| `moderation.ReportQueueTest` | criterion 55 - a banned moderator gets 403 user_banned when resolving | `integration.moderation.ReportQueueControllerTest` |
| `moderation.ReportQueueTest` | criterion 56 - a page of 20 cases costs the same statements as a page of 2 | `integration.moderation.ReportQueueServiceTest` |
| `moderation.ReportTest` | criterion 34 - a post and a comment are reported with each reason, details optional up to 300 | `integration.moderation.ReportControllerTest` |
| `moderation.ReportTest` | criterion 34 - details of 301 characters is 400 and registers nothing | `integration.moderation.ReportControllerTest` |
| `moderation.ReportTest` | criterion 35 - a missing or unknown reason is 400 | `integration.moderation.ReportControllerTest` |
| `moderation.ReportTest` | criterion 36 - reports of the same target join one OPEN case | `integration.moderation.ReportServiceTest` |
| `moderation.ReportTest` | criterion 36 - simultaneous first reports of different users leave one OPEN case with both reports | `integration.moderation.ReportServiceTest` |
| `moderation.ReportTest` | criterion 37 - a repeated first report leaves no empty case behind after a resolved one | `integration.moderation.ReportServiceTest` |
| `moderation.ReportTest` | criterion 37 - the same user reporting again gets 409 and the count does not change | `integration.moderation.ReportServiceTest` |
| `moderation.ReportTest` | criterion 38 - reporting your own post or comment is 403 cannot_report_own | `integration.moderation.ReportServiceTest` |
| `moderation.ReportTest` | criterion 39 - an unknown target is 404 and deleted or removed content is 409 | `integration.moderation.ReportServiceTest` |
| `moderation.ReportTest` | criterion 40 - reporting does not look at the course, even in a restricted category | `integration.moderation.ReportServiceTest` |
| `moderation.ReportTest` | criterion 41 - a banned user gets 403 user_banned before any other check | `integration.moderation.ReportControllerTest` |
| `moderation.ReportTest` | criterion 42 - no token is 401 | `integration.moderation.ReportControllerTest` |
| `moderation.ReportTest` | criterion 43 - a new user reporting after a resolved case opens a new OPEN case | `integration.moderation.ReportServiceTest` |
| `notification.NotificationDeliveryTest` | a publication set aside is sent again once it is readable and marked FAILED | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | an unreadable publication that used all its attempts does not block the resubmission | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | criterion 10 - a content transaction that rolls back leaves no publication and no notification | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | criterion 11 - publishing outside a transaction fails and publishes nothing | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | criterion 12 - a FAILED publication older than a minute is sent again, creates one notification and is deleted | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | criterion 12 - a publication that failed less than a minute ago waits | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | criterion 13 - exhausted publications do not keep a newer one from being sent again | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | criterion 13 - with 10 attempts it stays FAILED and a warning is logged(CapturedOutput) | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | criterion 13 - with 9 attempts it is sent again | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | criterion 14 - a publication half-way for more than 5 minutes becomes FAILED, a younger one does not | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | criterion 15 - the same event delivered twice keeps one notification | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | criterion 9 - a failing listener leaves the comment created and the publication FAILED | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationDeliveryTest` | unreadable publications are set aside and do not hold back a newer one(CapturedOutput) | `integration.notification.NotificationListenerDeliveryTest` |
| `notification.NotificationEditTest` | a mention removed by one edit and written again by another counts as added | `integration.notification.NotificationListenerEditTest` |
| `notification.NotificationEditTest` | an edit of the title alone publishes normally and notifies nobody | `integration.notification.NotificationListenerEditTest` |
| `notification.NotificationEditTest` | an edit that keeps a mention does not tell the new owner of the nickname | `integration.notification.NotificationListenerEditTest` |
| `notification.NotificationEditTest` | an edit that keeps a mention of a nickname nobody had tells nobody once someone takes it | `integration.notification.NotificationListenerEditTest` |
| `notification.NotificationEditTest` | criterion 24 - a mention added to a post or a comment notifies who had no notice of it | `integration.notification.NotificationListenerEditTest` |
| `notification.NotificationEditTest` | criterion 25 - keeping, removing and restoring a mention neither adds nor deletes a notification | `integration.notification.NotificationListenerEditTest` |
| `notification.NotificationEditTest` | criterion 26 - an edit that mentions the person answered adds no notification for them | `integration.notification.NotificationListenerEditTest` |
| `notification.NotificationEditTest` | criterion 27 - a refused edit publishes no event | `integration.notification.NotificationListenerEditTest` |
| `notification.NotificationMentionCapTest` | an edit fills only the places left, in the order of the body | `integration.notification.NotificationListenerMentionCapTest` |
| `notification.NotificationMentionCapTest` | an edit sent again after a failure still fills the places left in the order of the body | `integration.notification.NotificationListenerMentionCapTest` |
| `notification.NotificationMentionCapTest` | every event keeps the order of its mentions through the registry's serialization | `integration.notification.NotificationListenerMentionCapTest` |
| `notification.NotificationMentionCapTest` | replacing the ten mentioned by an edit notifies nobody else | `integration.notification.NotificationListenerMentionCapTest` |
| `notification.NotificationMentionCapTest` | the person answered, when mentioned, takes none of the ten places, on a new comment or an edit | `integration.notification.NotificationListenerMentionCapTest` |
| `notification.NotificationMentionCapTest` | the reply takes none of the ten places | `integration.notification.NotificationListenerMentionCapTest` |
| `notification.NotificationMentionCapTest` | two deliveries about one content at once still create at most ten mentions | `integration.notification.NotificationListenerMentionCapTest` |
| `notification.NotificationMentionTest` | criterion 17 - a mention in a post or in a comment notifies, without case | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationMentionTest` | criterion 17 - a nickname stored with capitals is mentioned in any case | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationMentionTest` | criterion 17 - an e-mail address and a longer nickname mention nobody | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationMentionTest` | criterion 18 - a mention only in the title notifies nobody | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationMentionTest` | criterion 19 - an unknown nickname and one's own publish normally and tell nobody | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationMentionTest` | criterion 20 - only the first ten mentioned are notified | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationMentionTest` | criterion 21 - who is answered and mentioned gets a single REPLY | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationMentionTest` | criterion 22 - a mentioned user who cannot write in the category is notified anyway | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationMentionTest` | criterion 23 - the notice goes to who held the nickname when it was written | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationMentionTest` | criterion 6 - the cut of the preview does not split a character in two | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationMentionTest` | criterion 6 - the preview of a post is its title and body, cut at 200 characters | `integration.notification.NotificationListenerMentionTest` |
| `notification.NotificationPolicyTest` | criteria 1 and 2 - a comment tells the author of what it answers | `notification.NotificationPolicyTest` |
| `notification.NotificationPolicyTest` | criteria 17 and 19 - a post tells whom it mentions, not its author | `notification.NotificationPolicyTest` |
| `notification.NotificationPolicyTest` | criterion 21 - who is answered and mentioned gets the reply only | `notification.NotificationPolicyTest` |
| `notification.NotificationPolicyTest` | criterion 26 - an edit that mentions the person answered adds no MENTION for them | `notification.NotificationPolicyTest` |
| `notification.NotificationPolicyTest` | criterion 3 - answering oneself tells nobody | `notification.NotificationPolicyTest` |
| `notification.NotificationPolicyTest` | mention cap - a full content admits no mention | `notification.NotificationPolicyTest` |
| `notification.NotificationPolicyTest` | mention cap - only the free places of the ten are filled, in order, and a reply or a known user takes none | `notification.NotificationPolicyTest` |
| `notification.NotificationReadRateLimitTest` | criterion 33 - a STUDENT who repeats the marking routes beyond any limit is never answered 429 | `integration.notification.NotificationReadRateLimitTest` |
| `notification.NotificationReadTest` | criterion 28 - the count has every unread notification of the caller, removed content included | `integration.notification.NotificationControllerTest` |
| `notification.NotificationReadTest` | criterion 29 - marking one answers 204, shows read and keeps the date of the first reading | `integration.notification.NotificationServiceTest` |
| `notification.NotificationReadTest` | criterion 30 - an unknown id and another user's notification are 404 notification_not_found | `integration.notification.NotificationServiceTest` |
| `notification.NotificationReadTest` | criterion 31 - read-all marks every unread one of the caller and nobody else's | `integration.notification.NotificationServiceTest` |
| `notification.NotificationReadTest` | criterion 32 - a banned user reads but does not mark | `integration.notification.NotificationControllerTest` |
| `notification.NotificationReplyTest` | an active comment on a removed post keeps the state of the comment | `integration.notification.NotificationListenerReplyTest` |
| `notification.NotificationReplyTest` | criterion 1 - a comment on another user's post notifies the author of the post | `integration.notification.NotificationListenerReplyTest` |
| `notification.NotificationReplyTest` | criterion 2 - a reply at level 3 notifies only the author of level 2 | `integration.notification.NotificationListenerReplyTest` |
| `notification.NotificationReplyTest` | criterion 3 - nobody is notified of their own comment or reply | `integration.notification.NotificationListenerReplyTest` |
| `notification.NotificationReplyTest` | criterion 4 - the list holds only the caller's notifications, newest first, in pages | `integration.notification.NotificationControllerTest` |
| `notification.NotificationReplyTest` | criterion 5 - a limit outside 1 to 50 is validation_failed and a bad cursor is invalid_cursor | `integration.notification.NotificationControllerTest` |
| `notification.NotificationReplyTest` | criterion 6 - actor and preview follow the source - current nickname and at most 200 characters | `integration.notification.NotificationListenerReplyTest` |
| `notification.NotificationReplyTest` | criterion 7 - a deleted or removed source keeps the notification, with its status and no actor or preview | `integration.notification.NotificationListenerReplyTest` |
| `notification.NotificationReplyTest` | criterion 8 - a page of 10 notifications by 10 actors costs the same statements as a page of 1 | `integration.notification.NotificationServiceTest` |
| `notification.NotificationReplyTest` | criterion 8 - a page of posts and comments by many actors costs a fixed number of statements | `integration.notification.NotificationServiceTest` |
| `profile.CourseTest` | criterion 16 - an admin creates a course, the name is 3 to 80 characters after trim | `integration.profile.CourseControllerTest` |
| `profile.CourseTest` | criterion 17 - a name taken in another case is 409 course_name_taken | `integration.profile.CourseServiceTest` |
| `profile.CourseTest` | criterion 18 - an admin renames, an unknown course is 404 and a name of another course is 409 | `integration.profile.CourseControllerTest` |
| `profile.CourseTest` | criterion 19 - a student and a moderator get 403 forbidden on POST and PATCH | `integration.profile.CourseControllerTest` |
| `profile.CourseTest` | criterion 20 - everyone logged in lists all courses in case insensitive alphabetical order | `integration.profile.CourseControllerTest` |
| `profile.CourseTest` | criterion 21 - patch me stores the course and me returns it, null before any choice | `integration.profile.MeControllerTest` |
| `profile.CourseTest` | criterion 22 - an unknown course is 404 and the profile is unchanged | `integration.profile.ProfileServiceTest` |
| `profile.CourseTest` | criterion 23 - each field is optional, neither is 400 | `integration.profile.MeControllerTest` |
| `profile.CourseTest` | criterion 24 - a banned user gets 403 user_banned on PATCH me | `integration.profile.MeControllerTest` |
| `profile.MeNicknameTest` | criterion 1 - patch returns the new nickname with banned false and GET me agrees | `integration.profile.MeControllerTest` |
| `profile.MeNicknameTest` | criterion 2 - a space, a missing field and an empty body fail | `integration.profile.MeControllerTest` |
| `profile.MeNicknameTest` | criterion 2 - length boundaries 2 and 31 fail, 3 and 30 pass | `integration.profile.MeControllerTest` |
| `profile.MeNicknameTest` | criterion 3 - another user's nickname is taken regardless of case | `integration.profile.ProfileServiceTest` |
| `profile.MeNicknameTest` | criterion 3 - the same user may change only the case of their own nickname | `integration.profile.ProfileServiceTest` |
| `profile.MeNicknameTest` | patch me requires a token | `integration.profile.MeControllerTest` |
| `profile.MeTest` | a taken nickname gets an underscore and 4 chars of the sub, ignoring case | `integration.profile.ProfileServiceTest` |
| `profile.MeTest` | first call creates the profile and returns id, nickname and sorted roles without prefix | `integration.profile.MeControllerTest` |
| `profile.MeTest` | me requires a token | `integration.profile.MeControllerTest` |
| `profile.MeTest` | missing preferred_username falls back to user_ plus 8 chars of the sub | `integration.profile.ProfileServiceTest` |
| `profile.MeTest` | second call returns the same nickname and does not create another row | `integration.profile.ProfileServiceTest` |
| `profile.MeTest` | two simultaneous first calls end with exactly one row and the same nickname | `integration.profile.ProfileServiceTest` |
| `profile.NicknameGeneratorTest` | cuts to 30 characters | `profile.NicknameGeneratorTest` |
| `profile.NicknameGeneratorTest` | lowercases and replaces characters outside a-z 0-9 underscore | `profile.NicknameGeneratorTest` |
| `profile.NicknameGeneratorTest` | missing or blank claim falls back to user_ plus 8 chars of the sub | `profile.NicknameGeneratorTest` |
| `profile.NicknameGeneratorTest` | suffix is underscore plus 4 chars of the sub and stays within 30 | `profile.NicknameGeneratorTest` |
| `profile.ProfileConcurrencyTest` | second insert for the same sub waits for the first and does nothing instead of failing | `integration.profile.ProfileConcurrencyTest` |
| `profile.ProfileLookupTest` | findDtos of an empty set is empty | `integration.profile.ProfileServiceTest` |
| `profile.ProfileLookupTest` | findDtos returns the known subs, skips the unknown and reports the ban state | `integration.profile.ProfileServiceTest` |
| `profile.ProfilePolicyTest` | criterion 43 - a banned profile is refused with 403 user_banned | `profile.ProfilePolicyTest` |
| `profile.ProfilePolicyTest` | criterion 43 - a profile that is not banned may write | `profile.ProfilePolicyTest` |
| `profile.WriteGateCoverageTest` | criterion 43 - a banned STUDENT gets 403 user_banned on every non-GET route, admin and moderation ones included | `integration.profile.WriteGateCoverageTest` |
| `profile.WriteGateCoverageTest` | criterion 43 - the enumeration finds the known write routes, so it is not vacuous | `integration.profile.WriteGateCoverageTest` |
| `profile.WriteGateTest` | a banned user gets 403 user_banned on a write but can still read | `integration.profile.WriteGateTest` |
| `profile.WriteGateTest` | a write by someone who never called me creates the profile and goes through | `integration.profile.WriteGateTest` |
| `profile.WriteGateTest` | a write without a token is still 401, not user_banned | `integration.profile.WriteGateTest` |
| `profile.WriteGateTest` | writes work again right after the ban is lifted | `integration.profile.WriteGateTest` |
| `security.KeycloakLoginTest` | realm rejects a user whose email is outside the institutional domain | `integration.security.KeycloakLoginTest` |
| `security.KeycloakLoginTest` | student logs in at keycloak and the api accepts the token | `integration.security.KeycloakLoginTest` |
| `security.SecurityTest` | admin role is granted and the category is created | `integration.security.SecurityTest` |
| `security.SecurityTest` | expired token returns 401 | `integration.security.SecurityTest` |
| `security.SecurityTest` | no token returns 401 unauthenticated with Bearer challenge | `integration.security.SecurityTest` |
| `security.SecurityTest` | student and moderator get 403 forbidden | `integration.security.SecurityTest` |
| `security.SecurityTest` | token from another issuer returns 401 | `integration.security.SecurityTest` |
| `security.SecurityTest` | token signed with another key returns 401 | `integration.security.SecurityTest` |
| `security.SecurityTest` | token without realm_access claim gets 403, not 500 | `integration.security.SecurityTest` |
| `security.ratelimit.RateLimitActionsTest` | criterion 10 - reports of posts and comments share one bucket of 5 | `integration.security.RateLimitActionsTest` |
| `security.ratelimit.RateLimitActionsTest` | criterion 11 - removing a vote and editing or deleting content never spend a token | `integration.security.RateLimitActionsTest` |
| `security.ratelimit.RateLimitActionsTest` | criterion 12 - a repeated report and a report of the user's own content are counted like any attempt | `integration.security.RateLimitActionsTest` |
| `security.ratelimit.RateLimitActionsTest` | criterion 13 - every non-GET route is either counted or on the explicit free list | `integration.security.RateLimitActionsTest` |
| `security.ratelimit.RateLimitActionsTest` | criterion 8 - ten comments pass, the eleventh is limited, and one token returns after 30 seconds | `integration.security.RateLimitActionsTest` |
| `security.ratelimit.RateLimitActionsTest` | criterion 9 - votes on posts and comments share one bucket of 60 | `integration.security.RateLimitActionsTest` |
| `security.ratelimit.RateLimitConfigTest` | application yaml binds the planned burst and refill of every action | `integration.security.RateLimitConfigTest` |
| `security.ratelimit.RateLimitPostTest` | criteria 1 and 4 - three posts pass, the fourth is 429 rate_limited and creates nothing | `integration.security.RateLimitPostTest` |
| `security.ratelimit.RateLimitPostTest` | criteria 2 and 3 - Retry-After counts the seconds left and the user posts again after the refill | `integration.security.RateLimitPostTest` |
| `security.ratelimit.RateLimitPostTest` | criterion 6 - an attempt the controller rejects spends a token too | `integration.security.RateLimitPostTest` |
| `security.ratelimit.RateLimitPrecedenceTest` | criterion 14 - a moderator and an admin are never limited and get no bucket | `integration.security.RateLimitPrecedenceTest` |
| `security.ratelimit.RateLimitPrecedenceTest` | criterion 15 - no token is 401 and spends nothing | `integration.security.RateLimitPrecedenceTest` |
| `security.ratelimit.RateLimitPrecedenceTest` | criterion 16 - a banned user gets user_banned even with an empty bucket, and a ban attempt spends nothing | `integration.security.RateLimitPrecedenceTest` |
| `security.ratelimit.RateLimitPrecedenceTest` | criterion 17 - an empty bucket answers 429 before the body is validated | `integration.security.RateLimitPrecedenceTest` |
| `security.ratelimit.RateLimiterTest` | criteria 8 to 10 - both targets of a vote and of a report land on one action | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criteria 8 to 10 - comment, vote and report buckets take their own burst and refill | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criterion 1 - the first 3 posts pass, the 4th is limited, another user is not affected | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criterion 11 - removing a vote, editing and deleting are not counted | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criterion 13 - only the counted routes map to an action | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criterion 18 - a bucket that is full again is dropped, a partly full one stays | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criterion 19 - two threads racing for the last token get exactly one | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criterion 2 - the limiter reports the seconds to the next token | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criterion 2 - the wait is whole seconds rounded up, at least 1 | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criterion 3 - a token comes back after the refill period, not before | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criterion 5 - an empty post bucket leaves the other actions of the same user alone | `security.RateLimiterTest` |
| `security.ratelimit.RateLimiterTest` | criterion 7 - capacity and refill come from the properties | `security.RateLimiterTest` |
| `web.ApiExceptionTest` | a code missing from the documented list is rejected | `web.ApiExceptionTest` |
| `web.ApiExceptionTest` | a domain error keeps its status and its stable code | `web.ApiExceptionTest` |
| `web.ErrorAndConfigTest` | issuer defaults to the local Keycloak realm | `integration.web.ErrorAndConfigTest` |
| `web.ErrorAndConfigTest` | unhandled exception returns 500 internal_error without leaking details | `integration.web.ErrorAndConfigTest` |
| `web.HealthAndErrorsTest` | error bodies carry title, detail and code | `integration.web.HealthAndErrorsTest` |
| `web.HealthAndErrorsTest` | health is public and reports UP | `integration.web.HealthAndErrorsTest` |
| `web.HealthAndErrorsTest` | unknown route returns problem json with not_found code | `integration.web.HealthAndErrorsTest` |
| `web.HealthAndErrorsTest` | unsupported Accept returns 406 not_acceptable, not 500 | `integration.web.HealthAndErrorsTest` |
| `web.HealthAndErrorsTest` | wrong method returns 405 method_not_allowed, not 500 | `integration.web.HealthAndErrorsTest` |
| `web.OpenApiContractTest` | committed openapi json matches the generated spec | `integration.web.OpenApiContractTest` |
| `web.OpenApiContractTest` | criterion 20 - the six counted routes document 429 rate_limited with Retry-After and no other route does | `integration.web.OpenApiContractTest` |
| `web.OpenApiContractTest` | docs describe the routes, the keycloak PKCE scheme and the shared error schema | `integration.web.OpenApiContractTest` |
| `web.ProblemCodesTest` | every status maps to the documented stable code | `web.ProblemCodesTest` |
| `web.ValidationProblemTest` | a body of another shape or no body at all says so | `integration.web.ValidationProblemTest` |
| `web.ValidationProblemTest` | a broken constraint names its field with the message of the annotation | `integration.web.ValidationProblemTest` |
| `web.ValidationProblemTest` | a value of the wrong type names its field and no class of the application | `integration.web.ValidationProblemTest` |
| `web.ValidationProblemTest` | bad JSON is told by line and column, without errors | `integration.web.ValidationProblemTest` |
| `web.ValidationProblemTest` | every broken constraint is listed, ordered by field | `integration.web.ValidationProblemTest` |
| `web.ValidationProblemTest` | the messages are English whatever the language asked for or of the machine | `integration.web.ValidationProblemTest` |

## Casos novos

| Classe | Caso |
| --- | --- |
| `integration.content.category.CategoryControllerCourseTest` | the allowed courses sent over HTTP are stored, answered and listed |
| `integration.content.category.CategoryServiceTest` | list orders the categories by name ignoring case |
| `integration.content.comment.CommentControllerTest` | a body the markdown rules refuse is a 400 problem over HTTP |
| `integration.content.comment.CommentControllerTest` | the list forwards the cursor and carries the vote of whoever calls |
| `integration.content.comment.CommentServiceMarkdownTest` | criteria 13 and 16 - the response and the row of a comment have the body without the address |
| `integration.content.comment.CommentServiceMarkdownTest` | criterion 10 - authorship, state and window of a comment are answered before the HTML |
| `integration.content.comment.CommentServiceMarkdownTest` | criterion 12 - an image is refused in a comment, nothing is stored or published |
| `integration.content.comment.CommentServiceMarkdownTest` | criterion 18 - a comment left empty is 400 |
| `integration.content.comment.CommentServiceMarkdownTest` | criterion 26 - a bare address of another scheme is refused in a comment, nothing is stored or published |
| `integration.content.comment.CommentServiceMarkdownTest` | criterion 7 - HTML is refused on create and edit of a comment, nothing is stored or published |
| `integration.content.comment.CommentServiceMarkdownTest` | criterion 8 - HTML in code is stored as sent in a comment |
| `integration.content.comment.CommentServiceTest` | a comment deleted by its author stays in the tree with its replies |
| `integration.content.comment.CommentServiceTest` | criterion 28 - the service refuses a limit outside 1 to 50 and an unknown post |
| `integration.content.comment.CommentServiceTest` | criterion 30 - someone who is not the author gets not_author on edit and delete |
| `integration.content.comment.CommentServiceTest` | criterion 4 - deleting a two day old comment is allowed |
| `integration.content.comment.CommentServiceTest` | the author edits a comment and editedAt is filled |
| `integration.content.comment.CommentVoteControllerTest` | a vote of -1 sent over HTTP counts as -1 |
| `integration.content.comment.CommentVoteControllerTest` | put and delete answer 200 with the score and myVote |
| `integration.content.comment.CommentVoteServiceTest` | criterion 38 - the service refuses an unknown comment and a value other than 1 or -1 |
| `integration.content.post.PostControllerTest` | a body the markdown rules refuse is a 400 problem over HTTP |
| `integration.content.post.PostControllerTest` | a post and the feed carry the vote of whoever calls |
| `integration.content.post.PostControllerTest` | a top feed without period covers one week |
| `integration.content.post.PostControllerTest` | search answers the page shape for q, categoryId, cursor and limit, and no token is 401 |
| `integration.content.post.PostControllerTest` | search forwards the category filter |
| `integration.content.post.PostControllerTest` | the author edits with 200 and deletes with 204, and the post reads as a placeholder |
| `integration.content.post.PostControllerTest` | the query parameters of the feed reach the service, sort, period and cursor included |
| `integration.content.post.PostServiceFeedHotTest` | criterion 4 - votes cast through the service drive the order |
| `integration.content.post.PostServiceFeedNewTest` | criterion 18 - an unknown category is category_not_found |
| `integration.content.post.PostServiceFeedNewTest` | criterion 19 - the service refuses a limit outside 1 to 50 and an unknown period |
| `integration.content.post.PostServiceFeedTopTest` | criterion 21 - the week period keeps the last seven days |
| `integration.content.post.PostServiceFeedTopTest` | criterion 21 - votes cast through the service drive the order |
| `integration.content.post.PostServiceMarkdownTest` | a table with too many cells is 400 for a post |
| `integration.content.post.PostServiceMarkdownTest` | criteria 13 and 16 - the response and the row of a post have the body without the address |
| `integration.content.post.PostServiceMarkdownTest` | criterion 10 - authorship, state and window of a post are answered before the HTML |
| `integration.content.post.PostServiceMarkdownTest` | criterion 12 - an image is refused in a post, nothing is stored or published |
| `integration.content.post.PostServiceMarkdownTest` | criterion 18 - a post may be left empty |
| `integration.content.post.PostServiceMarkdownTest` | criterion 26 - a bare address of another scheme is refused in a post, nothing is stored or published |
| `integration.content.post.PostServiceMarkdownTest` | criterion 7 - HTML is refused on create and edit of a post, nothing is stored or published |
| `integration.content.post.PostServiceMarkdownTest` | criterion 8 - HTML in code is stored as sent in a post |
| `integration.content.post.PostServiceTest` | criterion 13 - an unknown id is post_not_found |
| `integration.content.post.PostServiceTest` | criterion 15 - someone who is not the author gets not_author on edit and delete |
| `integration.content.post.PostServiceTest` | criterion 4 - deleting a two day old post is allowed |
| `integration.content.post.PostVoteControllerTest` | a vote of -1 sent over HTTP counts as -1 |
| `integration.content.post.PostVoteControllerTest` | put and delete answer 200 with the score and myVote |
| `integration.content.post.PostVoteServiceTest` | criterion 33 - the service refuses a value other than 1 or -1 and changes nothing |
| `integration.moderation.ModerationControllerTest` | a moderator and an admin may each ban, remove a post and remove a comment |
| `integration.moderation.ModerationControllerTest` | removing a comment and unbanning answer 204 |
| `integration.moderation.ModerationServiceTest` | a ban and the unban after it change the profile and are each recorded |
| `integration.moderation.ReportQueueControllerTest` | ACTIONED answers 204 and stores the reason trimmed |
| `integration.moderation.ReportQueueControllerTest` | a case is written with its documented fields |
| `integration.moderation.ReportQueueServiceResolutionTest` | criterion 50 - the service refuses ACTIONED without a valid reason and changes nothing |
| `integration.moderation.ReportQueueServiceTest` | criterion 47 - the service refuses a limit outside 1 to 50 and a malformed cursor |
| `integration.notification.NotificationControllerTest` | a notification is written with its documented fields |
| `integration.notification.NotificationControllerTest` | marking one and marking all answer 204 |
| `integration.notification.NotificationServiceTest` | list gives the newest first and pages by cursor without repeating |
| `integration.notification.NotificationServiceTest` | the unread count keeps the notification of removed content |
| `integration.profile.CourseServiceTest` | list orders the courses by name ignoring case |
| `integration.profile.CourseServiceTest` | rename changes the name, allows another case of its own and refuses another course's or an unknown id |
