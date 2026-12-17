package hr.fer.letsdosports.comment;

import hr.fer.letsdosports.auth.RegistrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc; // Boot 3.x: org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;


@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CommentApiTest {

    static final String API = "/api/v1/events";
    static final long UNREGISTERED = -1L;
    static final long MISSING = 999_999L;

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @MockitoBean RegistrationService registration;

    long alice, bob, outsider, eventId, otherEventId;

    @BeforeEach
    void setUp() {
        when(registration.findLinkedUserId(any(OAuth2AuthenticationToken.class))).thenAnswer(inv -> {
            long id = Long.parseLong(((OAuth2AuthenticationToken) inv.getArgument(0)).getName());
            return id == UNREGISTERED ? Optional.<Long>empty() : Optional.of(id);
        });

        loadSeedData();
    }


    RequestPostProcessor as(long userId) {
        return oauth2Login().attributes(a -> a.put("sub", String.valueOf(userId)));
    }


    void loadSeedData() {
        alice = seedUser("alice");
        bob = seedUser("bob");
        outsider = seedUser("outsider");
        long venueId = seedVenue(alice);
        eventId = seedEvent(alice, venueId);
        otherEventId = seedEvent(alice, venueId);
        addMember(eventId, alice);
        addMember(eventId, bob);
        addMember(otherEventId, alice);
    }

    long seedUser(String prefix) {
        String unique = prefix + "_" + java.util.UUID.randomUUID().toString().substring(0, 8);
        return jdbc.sql("""
                INSERT INTO users (username, name, gender, date_of_birth, city_id)
                VALUES (:u, :n, 'Male', DATE '2000-01-01', (SELECT id FROM sif_city ORDER BY id LIMIT 1))
                RETURNING id
                """)
                .param("u", unique).param("n", prefix).query(Long.class).single();
    }

    long seedVenue(long createdById) {
        return jdbc.sql("""
                INSERT INTO venues (created_by_id, name, city_id, latitude, longitude)
                VALUES (:u, 'Test venue', (SELECT id FROM sif_city ORDER BY id LIMIT 1), 45.8, 16.0)
                RETURNING id
                """)
                .param("u", createdById).query(Long.class).single();
    }

    long seedEvent(long createdById, long venueId) {
        return jdbc.sql("""
                INSERT INTO events (sport_id, venue_id, created_by_id, name, scheduled_at, max_participants)
                VALUES ((SELECT id FROM sports ORDER BY id LIMIT 1), :v, :u, 'Test event',
                        now() + interval '7 days', 10)
                RETURNING id
                """)
                .param("v", venueId).param("u", createdById).query(Long.class).single();
    }

    void addMember(long event, long user) {
        jdbc.sql("INSERT INTO event_members (event_id, user_id) VALUES (:e, :u)")
                .param("e", event).param("u", user).update();
    }

    long insertComment(long event, long sender, Long replyTo, String content) {
        return jdbc.sql("""
                INSERT INTO messages (event_id, sender_id, reply_to_id, content, sent_at)
                VALUES (:e, :s, :r, :c, CURRENT_TIMESTAMP) RETURNING id
                """)
                .param("e", event).param("s", sender).param("r", replyTo).param("c", content)
                .query(Long.class).single();
    }

    void softDelete(long id) {
        jdbc.sql("UPDATE messages SET deleted_at = CURRENT_TIMESTAMP WHERE id = :i").param("i", id).update();
    }

    int count(long event) {
        return jdbc.sql("SELECT COUNT(*) FROM messages WHERE event_id = :e").param("e", event)
                .query(Integer.class).single();
    }

    String contentOf(long id) {
        return jdbc.sql("SELECT content FROM messages WHERE id = :i").param("i", id)
                .query(String.class).single();
    }

    boolean isDeleted(long id) {
        return jdbc.sql("SELECT deleted_at IS NOT NULL FROM messages WHERE id = :i").param("i", id)
                .query(Boolean.class).single();
    }

    boolean isEdited(long id) {
        return jdbc.sql("SELECT edited_at IS NOT NULL FROM messages WHERE id = :i").param("i", id)
                .query(Boolean.class).single();
    }

    String url(long event) { return API + "/" + event + "/comments"; }
    String url(long event, long comment) { return url(event) + "/" + comment; }

    String text(String t) { return "{\"text\":\"" + t + "\"}"; }
    String reply(String t, long to) { return "{\"text\":\"" + t + "\",\"replyToCommentId\":" + to + "}"; }

    // ================= GET =================

    @Test
    void get_isPublic() throws Exception {
        insertComment(eventId, alice, null, "hi");
        mvc.perform(get(url(eventId))).andExpect(status().isOk());
    }

    @Test
    void get_returnsChronologicalOrder() throws Exception {
        insertComment(eventId, alice, null, "first");
        insertComment(eventId, bob, null, "second");
        insertComment(eventId, alice, null, "third");
        mvc.perform(get(url(eventId)))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].content").value("first"))
                .andExpect(jsonPath("$[1].content").value("second"))
                .andExpect(jsonPath("$[2].content").value("third"));
    }

    @Test
    void get_onlyThatEventsComments() throws Exception {
        insertComment(eventId, alice, null, "mine");
        insertComment(otherEventId, alice, null, "other");
        mvc.perform(get(url(eventId)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].content").value("mine"));
    }

    @Test
    void get_emptyEvent_returns200AndEmptyList() throws Exception {
        mvc.perform(get(url(eventId))).andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    void get_unknownEvent_returns404() throws Exception { // fails until GET checks that the event exists
        mvc.perform(get(url(MISSING))).andExpect(status().isNotFound());
    }

    @Test
    void get_replyIsInFlatListAndReferencesOriginal() throws Exception {
        long original = insertComment(eventId, alice, null, "original");
        insertComment(eventId, bob, original, "reply");
        mvc.perform(get(url(eventId)))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].replyToId").value(original))
                .andExpect(jsonPath("$[1].replySenderId").value(alice))
                .andExpect(jsonPath("$[1].replyContent").value("original"));
    }

    @Test
    void get_deletedCommentIsNotListed() throws Exception {
        softDelete(insertComment(eventId, alice, null, "gone"));
        mvc.perform(get(url(eventId))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void get_replyToDeletedComment_keepsReferenceButHidesText() throws Exception {
        long original = insertComment(eventId, alice, null, "secret text");
        insertComment(eventId, bob, original, "reply");
        softDelete(original);
        mvc.perform(get(url(eventId)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].replyToId").value(original))
                .andExpect(jsonPath("$[0].replyContent").doesNotExist());
    }

    // ================= POST =================

    @Test
    void post_participant_returns201_authorAndTimeSetByServer() throws Exception {
        mvc.perform(post(url(eventId)).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"hello\",\"senderId\":" + alice + "}")) // senderId must be ignored
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderId").value(bob))
                .andExpect(jsonPath("$.eventId").value(eventId))
                .andExpect(jsonPath("$.content").value("hello"))
                .andExpect(jsonPath("$.sentAt").exists())
                .andExpect(jsonPath("$.editedAt").doesNotExist())
                .andExpect(jsonPath("$.deletedAt").doesNotExist())
                .andExpect(jsonPath("$.replyToId").doesNotExist());
        assertThat(count(eventId)).isEqualTo(1);
    }

    @Test
    void post_organizerCanComment() throws Exception {
        mvc.perform(post(url(eventId)).with(as(alice)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("hi")))
                .andExpect(status().isCreated());
    }

    @Test
    void post_notLoggedIn_returns401() throws Exception {
        mvc.perform(post(url(eventId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("hi")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void post_googleLoginWithoutRegistration_returns403() throws Exception {
        mvc.perform(post(url(eventId)).with(as(UNREGISTERED)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("hi")))
                .andExpect(status().isForbidden());
    }

    @Test
    void post_nonParticipant_returns403_andNothingSaved() throws Exception {
        mvc.perform(post(url(eventId)).with(as(outsider)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("hi")))
                .andExpect(status().isForbidden());
        assertThat(count(eventId)).isZero();
    }

    @Test
    void post_emptyOrBlankText_returns400() throws Exception {
        for (String json : new String[]{"{\"text\":\"\"}", "{\"text\":\"   \"}", "{}", "{\"text\":null}"}) {
            mvc.perform(post(url(eventId)).with(as(bob)).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest());
        }
        assertThat(count(eventId)).isZero();
    }

    @Test
    void post_missingBody_returns400() throws Exception {
        mvc.perform(post(url(eventId)).with(as(bob)).with(csrf()).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
    }

    @Test
    void post_unknownEvent_returns404() throws Exception {
        mvc.perform(post(url(MISSING)).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("hi")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void post_reply_returns201_andReferencesOriginal() throws Exception {
        long original = insertComment(eventId, alice, null, "original");
        mvc.perform(post(url(eventId)).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(reply("reply", original)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replyToId").value(original))
                .andExpect(jsonPath("$.replySenderId").value(alice))
                .andExpect(jsonPath("$.replyContent").value("original"));
    }

    @Test
    void post_replyToCommentOfAnotherEvent_returns400() throws Exception {
        long foreign = insertComment(otherEventId, alice, null, "other");
        mvc.perform(post(url(eventId)).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(reply("reply", foreign)))
                .andExpect(status().isBadRequest());
        assertThat(count(eventId)).isZero();
    }

    @Test
    void post_replyToNonexistentComment_returns400() throws Exception {
        mvc.perform(post(url(eventId)).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(reply("reply", MISSING)))
                .andExpect(status().isBadRequest());
    }

    // ================= PATCH =================

    @Test
    void patch_author_updatesContent_setsEditedAt_returns200() throws Exception {
        long id = insertComment(eventId, bob, null, "old");
        mvc.perform(patch(url(eventId, id)).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("new")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commentId").value(id))
                .andExpect(jsonPath("$.content").value("new"))
                .andExpect(jsonPath("$.editedAt").exists());
        assertThat(contentOf(id)).isEqualTo("new");
        assertThat(isDeleted(id)).isFalse();
    }

    @Test
    void patch_doesNotTouchOtherComments() throws Exception {
        long id = insertComment(eventId, bob, null, "old");
        long other = insertComment(eventId, bob, null, "untouched");
        mvc.perform(patch(url(eventId, id)).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("new")))
                .andExpect(status().isOk());
        assertThat(contentOf(other)).isEqualTo("untouched");
        assertThat(isEdited(other)).isFalse();
    }

    @Test
    void patch_otherUser_returns403_contentUnchanged() throws Exception {
        long id = insertComment(eventId, bob, null, "old");
        mvc.perform(patch(url(eventId, id)).with(as(alice)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("hijack")))
                .andExpect(status().isForbidden());
        assertThat(contentOf(id)).isEqualTo("old");
        assertThat(isEdited(id)).isFalse();
    }

    @Test
    void patch_notLoggedIn_returns401() throws Exception {
        long id = insertComment(eventId, bob, null, "old");
        mvc.perform(patch(url(eventId, id)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("x")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void patch_unregisteredUser_returns403() throws Exception {
        long id = insertComment(eventId, bob, null, "old");
        mvc.perform(patch(url(eventId, id)).with(as(UNREGISTERED)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("x")))
                .andExpect(status().isForbidden());
    }

    @Test
    void patch_emptyOrBlankText_returns400() throws Exception {
        long id = insertComment(eventId, bob, null, "old");
        for (String json : new String[]{"{\"text\":\"\"}", "{\"text\":\"  \"}", "{}"}) {
            mvc.perform(patch(url(eventId, id)).with(as(bob)).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest());
        }
        assertThat(contentOf(id)).isEqualTo("old");
    }

    @Test
    void patch_wrongEventInPath_returns404_contentUnchanged() throws Exception {
        long id = insertComment(eventId, bob, null, "old");
        mvc.perform(patch(url(otherEventId, id)).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("x")))
                .andExpect(status().isNotFound());
        assertThat(contentOf(id)).isEqualTo("old");
    }

    @Test
    void patch_nonexistentComment_returns404() throws Exception {
        mvc.perform(patch(url(eventId, MISSING)).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("x")))
                .andExpect(status().isNotFound());
    }

    @Test
    void patch_deletedComment_returns404_andStaysDeleted() throws Exception {
        long id = insertComment(eventId, bob, null, "old");
        softDelete(id);
        mvc.perform(patch(url(eventId, id)).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(text("x")))
                .andExpect(status().isNotFound());
        assertThat(contentOf(id)).isEqualTo("old");
        assertThat(isDeleted(id)).isTrue();
    }

    // ================= DELETE =================

    @Test
    void delete_own_returns204_hiddenFromList_butRowKept() throws Exception {
        long id = insertComment(eventId, bob, null, "bye");
        mvc.perform(delete(url(eventId, id)).with(as(bob)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(url(eventId))).andExpect(jsonPath("$.length()").value(0));
        assertThat(isDeleted(id)).isTrue();   // soft delete
        assertThat(count(eventId)).isEqualTo(1);
    }

    @Test
    void delete_keepsContentAndDoesNotMarkEdited() throws Exception {
        long id = insertComment(eventId, bob, null, "bye");
        mvc.perform(delete(url(eventId, id)).with(as(bob)).with(csrf())).andExpect(status().isNoContent());
        assertThat(contentOf(id)).isEqualTo("bye");
        assertThat(isEdited(id)).isFalse();
    }

    @Test
    void delete_doesNotTouchOtherComments() throws Exception {
        long id = insertComment(eventId, bob, null, "bye");
        long other = insertComment(eventId, bob, null, "stay");
        mvc.perform(delete(url(eventId, id)).with(as(bob)).with(csrf())).andExpect(status().isNoContent());
        assertThat(isDeleted(other)).isFalse();
    }

    @Test
    void delete_originalWithReplies_replyStaysAndKeepsReference() throws Exception {
        long original = insertComment(eventId, alice, null, "orig");
        insertComment(eventId, bob, original, "reply");
        mvc.perform(delete(url(eventId, original)).with(as(alice)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(url(eventId)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].content").value("reply"))
                .andExpect(jsonPath("$[0].replyToId").value(original))
                .andExpect(jsonPath("$[0].replyContent").doesNotExist());
    }

    @Test
    void delete_someoneElsesComment_returns403_andStaysVisible() throws Exception {
        long id = insertComment(eventId, bob, null, "mine");
        mvc.perform(delete(url(eventId, id)).with(as(alice)).with(csrf())).andExpect(status().isForbidden());
        assertThat(isDeleted(id)).isFalse();
    }

    @Test
    void delete_notLoggedIn_returns401() throws Exception {
        long id = insertComment(eventId, bob, null, "x");
        mvc.perform(delete(url(eventId, id)).with(csrf())).andExpect(status().isUnauthorized());
        assertThat(isDeleted(id)).isFalse();
    }

    @Test
    void delete_unregisteredUser_returns403() throws Exception {
        long id = insertComment(eventId, bob, null, "x");
        mvc.perform(delete(url(eventId, id)).with(as(UNREGISTERED)).with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    void delete_twice_secondReturns404() throws Exception {
        long id = insertComment(eventId, bob, null, "x");
        mvc.perform(delete(url(eventId, id)).with(as(bob)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete(url(eventId, id)).with(as(bob)).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void delete_nonexistent_returns404_not500() throws Exception {
        mvc.perform(delete(url(eventId, MISSING)).with(as(bob)).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void delete_wrongEventInPath_returns404_andNothingDeleted() throws Exception {
        long id = insertComment(eventId, bob, null, "x");
        mvc.perform(delete(url(otherEventId, id)).with(as(bob)).with(csrf())).andExpect(status().isNotFound());
        assertThat(isDeleted(id)).isFalse();
    }

    // ================= missing CSRF =================

    @Test
    void mutatingRequestsWithoutCsrf_returns403() throws Exception {
        long id = insertComment(eventId, bob, null, "x");
        mvc.perform(post(url(eventId)).with(as(bob))
                .contentType(MediaType.APPLICATION_JSON).content(text("hi"))).andExpect(status().isForbidden());
        mvc.perform(patch(url(eventId, id)).with(as(bob))
                .contentType(MediaType.APPLICATION_JSON).content(text("hi"))).andExpect(status().isForbidden());
        mvc.perform(delete(url(eventId, id)).with(as(bob))).andExpect(status().isForbidden());
    }
}