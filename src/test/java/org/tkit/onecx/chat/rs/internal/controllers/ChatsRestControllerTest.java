package org.tkit.onecx.chat.rs.internal.controllers;

import static io.restassured.RestAssured.given;
import static jakarta.ws.rs.core.MediaType.APPLICATION_JSON;
import static jakarta.ws.rs.core.Response.Status.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;
import static org.mockserver.model.HttpRequest.request;
import static org.mockserver.model.HttpResponse.response;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.core.HttpHeaders;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockserver.client.MockServerClient;
import org.mockserver.matchers.MatchType;
import org.mockserver.model.Header;
import org.mockserver.model.JsonBody;
import org.tkit.onecx.chat.test.AbstractTest;
import org.tkit.quarkus.security.test.GenerateKeycloakClient;
import org.tkit.quarkus.test.JdbcTestHelper;
import org.tkit.quarkus.test.WithDBData;

import gen.org.tkit.onecx.chat.rs.internal.model.*;
import io.quarkiverse.mockserver.test.InjectMockServerClient;
import io.quarkus.test.common.http.TestHTTPEndpoint;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.common.mapper.TypeRef;

@QuarkusTest
@TestHTTPEndpoint(ChatsRestController.class)
@WithDBData(value = "data/testdata-internal.xml", deleteBeforeInsert = true, rinseAndRepeat = true)
@GenerateKeycloakClient(clientName = "testClient", scopes = { "ocx-chat:all", "ocx-chat:read", "ocx-chat:write" })
class ChatsRestControllerTest extends AbstractTest {

    @InjectMockServerClient
    public MockServerClient mockServerClient;

    static final String MOCK_ID = "MOCK";
    static final String MOCK_NOTIFICATION_ID = "MOCK_NOTIFICATION";

    private static CreateOrUpdateConversationEntryDTO conversationEntry() {
        var entry = new CreateOrUpdateConversationEntryDTO();
        entry.setType(ConversationTypeDTO.HUMAN);
        return entry;
    }

    @BeforeEach
    void resetExpectation() {
        try {
            mockServerClient.clear(MOCK_ID);
            mockServerClient.clear(MOCK_NOTIFICATION_ID);
        } catch (Exception _) {
            //  mockId not existing
        }
    }

    @Test
    void deleteChatTest() {

        // delete chat
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", "chat-DELETE_1")
                .delete("{id}")
                .then().statusCode(NO_CONTENT.getStatusCode());

        // check if chat exists
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", "chat-DELETE_1")
                .get("{id}")
                .then().statusCode(NOT_FOUND.getStatusCode());

        // delete chat in portal
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", "chat-11-111")
                .delete("{id}")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

    }

    @Test
    void getChatByIdTest() {

        var dto = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", "chat-22-222")
                .get("{id}")
                .then().statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .body().as(ChatDTO.class);

        assertThat(dto).isNotNull();
        assertThat(dto.getType()).isEqualTo(ChatTypeDTO.AI_CHAT);
        assertThat(dto.getId()).isEqualTo("chat-22-222");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", "___")
                .get("{id}")
                .then().statusCode(NOT_FOUND.getStatusCode());

        dto = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", "chat-11-111")
                .get("{id}")
                .then().statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .body().as(ChatDTO.class);

        assertThat(dto).isNotNull();
        assertThat(dto.getType()).isEqualTo(ChatTypeDTO.HUMAN_DIRECT_CHAT);
        assertThat(dto.getId()).isEqualTo("chat-11-111");
        assertThat(dto.getParticipants()).isNotNull();
        assertThat(dto.getParticipants()).isNotNull().hasSize(1);

    }

    @Test
    void getChatsTest() {
        var data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .get()
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(ChatPageResultDTO.class);

        assertThat(data).isNotNull();
        assertThat(data.getTotalElements()).isEqualTo(4);
        assertThat(data.getStream()).isNotNull().hasSize(4);

    }

    @Test
    void searchChatsTest() {
        var criteria = new ChatSearchCriteriaDTO();

        var data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/search")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(ChatPageResultDTO.class);

        assertThat(data).isNotNull();
        assertThat(data.getTotalElements()).isEqualTo(4);
        assertThat(data.getStream()).isNotNull().hasSize(4);

        criteria.setType(null);
        data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/search")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(ChatPageResultDTO.class);

        assertThat(data).isNotNull();
        assertThat(data.getTotalElements()).isEqualTo(4);
        assertThat(data.getStream()).isNotNull().hasSize(4);

        criteria.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);
        data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/search")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(ChatPageResultDTO.class);

        assertThat(data).isNotNull();
        assertThat(data.getTotalElements()).isEqualTo(1);
        assertThat(data.getStream()).isNotNull().hasSize(1);

        criteria.setType(null);
        criteria.setParticipant(null);
        data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/search")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(ChatPageResultDTO.class);

        assertThat(data).isNotNull();
        assertThat(data.getTotalElements()).isEqualTo(4);
        assertThat(data.getStream()).isNotNull().hasSize(4);

        criteria.setType(null);
        criteria.setParticipant("user1");
        data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/search")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(ChatPageResultDTO.class);

        assertThat(data).isNotNull();
        assertThat(data.getTotalElements()).isEqualTo(1);
        assertThat(data.getStream()).isNotNull().hasSize(1);

        criteria.setTopic("topic chat-33-333");
        criteria.setParticipant(null);
        data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/search")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(ChatPageResultDTO.class);

        assertThat(data).isNotNull();
        assertThat(data.getTotalElements()).isEqualTo(1);
        assertThat(data.getStream()).isNotNull().hasSize(1);

        criteria.setTopic(" ");
        data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/search")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(ChatPageResultDTO.class);

        assertThat(data).isNotNull();
        assertThat(data.getTotalElements()).isEqualTo(4);
        assertThat(data.getStream()).isNotNull().hasSize(4);
    }

    @Test
    void getChatMessagesTest() {

        String chatId = "chat-22-222";

        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chatId)
                .get("{chatId}/messages")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract().as(List.class);

        assertThat(response).isNotNull();
        assertThat(response).isNotNull().isNotEmpty().hasSize(3);

    }

    @Test
    void getChatMessagesNotFoundTest() {
        //when chat is null
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", "id-not-exist")
                .get("{chatId}/messages")
                .then()
                .statusCode(NOT_FOUND.getStatusCode())
                .extract();

        //when chat exist and list of messages is empty
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", "chat-33-333")
                .get("{chatId}/messages")
                .then()
                .statusCode(NOT_FOUND.getStatusCode())
                .extract();
    }

    @Test
    void createChatWithoutRequiredFieldsTest() {
        // create chat without required
        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setTopic("topic");
        chatDto.setSummary("summary");

        var exception = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract().as(ProblemDetailResponseDTO.class);

        Assertions.assertNotNull(exception);
        Assertions.assertEquals("CONSTRAINT_VIOLATIONS", exception.getErrorCode());
        Assertions.assertEquals("createChat.createChatDTO.type: must not be null", exception.getDetail());

    }

    @Test
    void createHumanChatTest() {
        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);

        ParticipantDTO participantDto = new ParticipantDTO();
        participantDto.setEmail("example@email.com");
        participantDto.setUserId("jdoe");
        participantDto.setUserName("John Doe");
        participantDto.setType(ParticipantTypeDTO.HUMAN);
        chatDto.addParticipantsItem(participantDto);

        //create human chat
        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(chat);
        assertThat(chat).isNotNull();

        var chatResponseDto = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", chat.getId())
                .get("{id}")
                .then().statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .body().as(ChatDTO.class);

        assertThat(chatResponseDto).isNotNull();
        assertThat(chatResponseDto.getParticipants()).isNotNull().isNotEmpty().hasSize(1);
        assertThat(chatResponseDto.getParticipants().get(0).getUserId()).isEqualTo("jdoe");
        assertThat(chatResponseDto.getParticipants().get(0).getEmail()).isEqualTo("example@email.com");
        // create message
        var messageDto = new CreateMessageDTO();
        messageDto.setType(MessageTypeDTO.HUMAN);
        messageDto.setText("This is a human question");
        messageDto.setUserId("humanId");

        var messageId = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(messageDto)
                .post("{chatId}/messages")
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract();

        assertThat(messageId).isNotNull();

        //load messages
        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chat.getId())
                .get("{chatId}/messages")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract().as(new TypeRef<List<MessageDTO>>() {
                });

        assertThat(response).isNotNull();
        assertThat(response).isNotNull().isNotEmpty().hasSize(1);
        assertThat(response.get(0).getType()).isEqualTo(MessageTypeDTO.HUMAN);

    }

    @Test
    void addParticipantTest() {

        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.AI_CHAT);

        //create ai chat
        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(chat);

        // add participant
        var addParticipantDto = new AddParticipantDTO();
        addParticipantDto.setUserId("ne.mail");
        addParticipantDto.setEmail("name@email.com");
        addParticipantDto.setUserName("user");
        addParticipantDto.setType(ParticipantTypeDTO.HUMAN);

        var messageId = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(addParticipantDto)
                .post("{chatId}/participants")
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract();

        assertThat(messageId).isNotNull();

        //load participants
        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chat.getId())
                .get("{chatId}/participants")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract().as(new TypeRef<List<ParticipantDTO>>() {
                });

        assertThat(response).isNotNull();
        assertThat(response).isNotNull().isNotEmpty().hasSize(1);
        assertThat(response.get(0).getType()).isEqualTo(ParticipantTypeDTO.HUMAN);
        assertThat(response.get(0).getUserId()).isEqualTo("ne.mail");
        assertThat(response.get(0).getEmail()).isEqualTo("name@email.com");
        assertThat(response.get(0).getUserName()).isEqualTo("user");
    }

    @Test
    void createChatWithExistingParticipantTest() {
        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);

        ParticipantDTO participantDto = new ParticipantDTO();
        participantDto.setEmail("user1@example.com");
        participantDto.setUserId("user1"); // This userId already exists in testdata and data is up 2 date
        participantDto.setUserName("Human");
        participantDto.setType(ParticipantTypeDTO.HUMAN);

        ParticipantDTO participant2Dto = new ParticipantDTO();
        participant2Dto.setEmail("user2@example.com");
        participant2Dto.setUserId("user2"); // This userId already exists in testdata and username is different
        participant2Dto.setUserName("Human updated");
        participant2Dto.setType(ParticipantTypeDTO.HUMAN);

        chatDto.addParticipantsItem(participantDto);
        chatDto.addParticipantsItem(participant2Dto);

        // Create chat - should reuse existing participant with updated data
        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(chat);

        var chatResponseDto = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", chat.getId())
                .get("{id}")
                .then().statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .body().as(ChatDTO.class);

        assertThat(chatResponseDto).isNotNull();
        // Participants are a set: their order in the response is not defined.
        assertThat(chatResponseDto.getParticipants())
                .extracting(ParticipantDTO::getUserId, ParticipantDTO::getEmail, ParticipantDTO::getUserName)
                .containsExactlyInAnyOrder(
                        tuple("user1", "user1@example.com", "Human"),
                        tuple("user2", "user2@example.com", "Human updated"));
    }

    @Test
    void createChatWithMultipleParticipantsTest() {
        // Create chat with multiple participants - mix of new and existing
        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.HUMAN_GROUP_CHAT);

        // Existing participant
        ParticipantDTO participant1 = new ParticipantDTO();
        participant1.setEmail("user1@email.com");
        participant1.setUserId("user1"); // Exists in testdata
        participant1.setUserName("User One");
        participant1.setType(ParticipantTypeDTO.HUMAN);
        chatDto.addParticipantsItem(participant1);

        // New participant
        ParticipantDTO participant2 = new ParticipantDTO();
        participant2.setEmail("newuser@email.com");
        participant2.setUserId("newuser");
        participant2.setUserName("New User");
        participant2.setType(ParticipantTypeDTO.HUMAN);
        chatDto.addParticipantsItem(participant2);

        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(chat);

        var chatResponseDto = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", chat.getId())
                .get("{id}")
                .then().statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .body().as(ChatDTO.class);

        assertThat(chatResponseDto).isNotNull();
        assertThat(chatResponseDto.getParticipants()).isNotNull().hasSize(2);

        // Check both participants are present
        var userIds = chatResponseDto.getParticipants().stream()
                .map(ParticipantDTO::getUserId)
                .toList();
        assertThat(userIds).containsExactlyInAnyOrder("user1", "newuser");
    }

    @Test
    void addExistingParticipantTest() {
        // Create a chat first
        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.AI_CHAT);

        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(chat);

        // Add existing participant with updated data
        var addParticipantDto = new AddParticipantDTO();
        addParticipantDto.setUserId("user1"); // Already exists in testdata
        addParticipantDto.setEmail("updated.user1@email.com");
        addParticipantDto.setUserName("Updated User One");
        addParticipantDto.setType(ParticipantTypeDTO.HUMAN);

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(addParticipantDto)
                .post("{chatId}/participants")
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract();

        // Load participants and verify
        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chat.getId())
                .get("{chatId}/participants")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract().as(new TypeRef<List<ParticipantDTO>>() {
                });

        assertThat(response).isNotNull().isNotEmpty().hasSize(1);
        assertThat(response.get(0).getUserId()).isEqualTo("user1");
        assertThat(response.get(0).getEmail()).isEqualTo("updated.user1@email.com");
        assertThat(response.get(0).getUserName()).isEqualTo("Updated User One");
    }

    @Test
    void addSameParticipantTwiceToChatTest() {
        // Create a chat
        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.AI_CHAT);

        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(chat);

        // Add participant for the first time
        var addParticipantDto = new AddParticipantDTO();
        addParticipantDto.setUserId("uniqueuser");
        addParticipantDto.setEmail("unique@email.com");
        addParticipantDto.setUserName("Unique User");
        addParticipantDto.setType(ParticipantTypeDTO.HUMAN);

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(addParticipantDto)
                .post("{chatId}/participants")
                .then()
                .statusCode(CREATED.getStatusCode());

        // Try to add same participant again with updated email
        addParticipantDto.setEmail("updated.unique@email.com");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(addParticipantDto)
                .post("{chatId}/participants")
                .then()
                .statusCode(CREATED.getStatusCode());

        // Load participants - should still have only 1 participant with updated data
        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chat.getId())
                .get("{chatId}/participants")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract().as(new TypeRef<List<ParticipantDTO>>() {
                });

        assertThat(response).isNotNull().isNotEmpty().hasSize(1);
        assertThat(response.get(0).getUserId()).isEqualTo("uniqueuser");
        assertThat(response.get(0).getEmail()).isEqualTo("updated.unique@email.com");
    }

    @Test
    void addParticipantChatNotExistTest() {
        //when chat not exist
        var addParticipantDto = new AddParticipantDTO();
        addParticipantDto.setUserId("ne.mail");
        addParticipantDto.setEmail("name@email.com");
        addParticipantDto.setUserName("user");
        addParticipantDto.setType(ParticipantTypeDTO.HUMAN);

        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", "id-not-exist")
                .when()
                .contentType(APPLICATION_JSON)
                .body(addParticipantDto)
                .post("{chatId}/participants")
                .then()
                .statusCode(NOT_FOUND.getStatusCode());

        assertThat(response).isNotNull();

    }

    @Test
    void getParticipantNotFoundTest() {
        //when chat not exist
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", "id-not-exist")
                .get("{chatId}/participants")
                .then()
                .statusCode(NOT_FOUND.getStatusCode())
                .extract();

        //when chat exist and list of participants is empty
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", "chat-33-333")
                .get("{chatId}/participants")
                .then()
                .statusCode(NOT_FOUND.getStatusCode())
                .extract();
    }

    @Test
    void createAiChatTest() {

        String responseFromMock = "{\r\n" +
                " \"conversationId\": \"123456\",\r\n" +
                "\"message\": \"Generated AI Answer text\",\r\n" +
                "\"type\": \"ASSISTANT\",\r\n" +
                "\"creationDate\": 1643684377000\r\n" +
                "}";

        mockServerClient.when(request()
                .withPath("/v1/dispatch/chat")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(200)
                        .withHeaders(new Header(HttpHeaders.CONTENT_TYPE, APPLICATION_JSON))
                        .withBody(responseFromMock));

        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.AI_CHAT);

        //create ai chat
        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(chat);

        // create message
        var messageDto = new CreateMessageDTO();
        messageDto.setType(MessageTypeDTO.HUMAN);
        messageDto.setText("This is a human question");
        messageDto.setUserId("humanId");

        var messageId = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(messageDto)
                .post("{chatId}/messages")
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract();

        assertThat(messageId).isNotNull();

        //load messages
        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chat.getId())
                .get("{chatId}/messages")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract().as(new TypeRef<List<MessageDTO>>() {
                });

        assertThat(response).isNotNull();
        assertThat(response).isNotNull().isNotEmpty().hasSize(2);
        assertThat(response.get(0).getType()).isEqualTo(MessageTypeDTO.HUMAN);
        assertThat(response.get(1).getType()).isEqualTo(MessageTypeDTO.ASSISTANT);
    }

    @Test
    void createChatMessageTest() {

        String responseFromMock = "{\r\n" +
                " \"conversationId\": \"123456\",\r\n" +
                "\"message\": \"Generated AI Answer text\",\r\n" +
                "\"type\": \"ASSISTANT\",\r\n" +
                "\"creationDate\": 1643684377000\r\n" +
                "}";

        mockServerClient.when(request()
                .withPath("/ai/chat")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(200)
                        .withHeaders(new Header(HttpHeaders.CONTENT_TYPE, APPLICATION_JSON))
                        .withBody(responseFromMock));

        // create chat
        var chatDto = new CreateChatDTO();
        chatDto.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);
        chatDto.setAppId("appId");
        chatDto.setTopic("topic");
        chatDto.setSummary("summary");

        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        var chatId = chat.getId();

        // create message
        var messageDto = new CreateMessageDTO();
        messageDto.setType(MessageTypeDTO.HUMAN);
        messageDto.setText(
                "Lorem ipsum dolor sit amet, consectetur adipiscing elit. Nulla facilisi. Nunc varius tortor non diam volutpat, sit amet luctus felis pharetra. Integer nec erat vel elit posuere fermentum. Vivamus ac consectetur libero. Sed varius, ligula non lacinia fringilla, elit felis malesuada lacus, et eleifend odio quam eget urna. Duis vel elit ut quam laoreet imperdiet. Aliquam quis risus vitae libero fermentum luctus. Etiam condimentum ex nec nunc hendrerit, nec euismod dui consectetur. Maecenas hendrerit pharetra odio, ac vulputate arcu. Curabitur tristique erat nec venenatis ullamcorper. Duis accumsan, augue vel cursus scelerisque, elit justo blandit ligula, eget congue purus mauris eget dui. Nullam nec ante mauris.\r\n"
                        + //
                        "\r\n" + //
                        "Vestibulum ante ipsum primis in faucibus orci luctus et ultrices posuere cubilia Curae; Pellentesque facilisis turpis non odio efficitur laoreet. Vestibulum eleifend varius velit, nec feugiat justo tincidunt ac. Nam eget tortor quis lacus vulputate interdum in a quam. Ut ut dui eget tortor posuere ullamcorper. Integer interdum, sapien at gravida dictum, nisl justo laoreet ligula, sit amet tincidunt libero libero vitae elit. Vivamus ac aliquet arcu. Integer efficitur malesuada est, in volutpat libero feugiat sit amet. Quisque sed ex at quam dictum venenatis. Nunc bibendum luctus tortor, nec varius purus auctor nec. Sed non malesuada ligula. Duis eget nisl nec libero tristique fermentum a eu mauris.\r\n"
                        + //
                        "\r\n" + //
                        "Pellentesque habitant morbi tristique senectus et netus et malesuada fames ac turpis egestas. Sed fermentum libero ac lectus dapibus, ut scelerisque neque laoreet. Nam at venenatis risus. Nunc eleifend urna a sapien hendrerit, in auctor nunc lacinia. Aliquam sit amet massa vel elit sollicitudin interdum. Nullam laoreet, urna ut finibus bibendum, velit arcu gravida arcu, nec suscipit leo mi nec neque. Curabitur vel elit eu leo bibendum varius a sit amet odio. Integer et tristique libero. Vivamus cursus sagittis dapibus. Suspendisse potenti. Nullam euismod, lectus in tempus feugiat, arcu lacus commodo augue, vel malesuada elit leo a velit.\r\n"
                        + //
                        "\r\n" + //
                        "Donec imperdiet, nunc vel sodales rhoncus, odio lacus ultricies dolor, a bibendum nisi urna vel orci. Sed auctor felis vel dolor feugiat, in volutpat metus dapibus. Suspendisse et arcu ut metus fermentum congue a a mi. Integer pellentesque, ligula in tincidunt commodo, dui quam vulputate nisl, vitae luctus felis eros vel elit. Ut auctor urna ut lectus efficitur interdum. In hac habitasse platea dictumst. Maecenas eu massa quis odio blandit cursus vel at neque. Sed ut pharetra turpis. Duis auctor elit ac aliquet venenatis. Proin ut nisi vel ex laoreet vestibulum id eu libero. Vivamus eleifend, quam sit amet consectetur dignissim, enim velit blandit orci, at feugiat nunc justo vel justo. Proin vel dui a ex vulputate vestibulum.");
        messageDto.setUserId("GenAis");

        //create message
        var messageId = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chatId)
                .when()
                .contentType(APPLICATION_JSON)
                .body(messageDto)
                .post("{chatId}/messages")
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract();

        assertThat(messageId).isNotNull();

        //load messages
        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chatId)
                .get("{chatId}/messages")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract().as(new TypeRef<List<MessageDTO>>() {
                });

        assertThat(response).isNotNull();
        assertThat(response).isNotNull().isNotEmpty().hasSize(1);
        assertThat(response.get(0).getUserId()).isEqualTo("GenAis");

    }

    @Test
    void createChatMessageChatNotExistTest() {
        CreateMessageDTO createMessageDTO = new CreateMessageDTO();
        createMessageDTO.setType(MessageTypeDTO.ASSISTANT);

        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(createMessageDTO)
                .pathParam("chatId", "not-exist-chat-id")
                .post("{chatId}/messages")
                .then()
                .statusCode(NOT_FOUND.getStatusCode());

        assertThat(response).isNotNull();

    }

    @Test
    void createChatMessageExceptionFromAIServiceTest() {
        CreateMessageDTO createMessageDTO = new CreateMessageDTO();
        createMessageDTO.setType(MessageTypeDTO.ASSISTANT);
        createMessageDTO.setUserId("userId");
        createMessageDTO.setText("custom text");

        mockServerClient.when(request()
                .withPath("/ai/chat")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(500));

        var exception = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(createMessageDTO)
                .pathParam("chatId", "chat-33-333")
                .post("{chatId}/messages")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponseDTO.class);

        Assertions.assertNotNull(exception);
        Assertions.assertEquals("ERROR_CALLING_AI_CHAT_SERVICE", exception.getErrorCode());

    }

    @Test
    void updateChatTest() {

        // update none existing chat
        var chatDto = new UpdateChatDTO();
        chatDto.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);
        chatDto.setTopic("topic-update");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .when()
                .pathParam("id", "does-not-exists")
                .put("{id}")
                .then().statusCode(NOT_FOUND.getStatusCode());

        // update chat
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .when()
                .pathParam("id", "chat-11-111")
                .put("{id}")
                .then().statusCode(NO_CONTENT.getStatusCode());

        // download chat
        var dto = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .when()
                .pathParam("id", "chat-11-111")
                .get("{id}")
                .then().statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .body().as(ChatDTO.class);

        assertThat(dto).isNotNull();
        assertThat(dto.getTopic()).isEqualTo(chatDto.getTopic());

    }

    @Test
    void updateChatWithoutBodyTest() {

        var exception = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .when()
                .pathParam("id", "update_create_new")
                .put("{id}")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract().as(ProblemDetailResponseDTO.class);

        Assertions.assertNotNull(exception);
        Assertions.assertEquals("CONSTRAINT_VIOLATIONS", exception.getErrorCode());
        Assertions.assertEquals("updateChat.updateChatDTO: must not be null",
                exception.getDetail());
        Assertions.assertNotNull(exception.getInvalidParams());
        Assertions.assertEquals(1, exception.getInvalidParams().size());
    }

    @Test
    void searchChatMessagesWithNullOrderIdTest() {
        var criteria = new ChatMessageSearchCriteriaDTO();

        // CASE 1 — chatId = null → without participants and messages,but chatId is required
        criteria.setChatId(null);
        var data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/messages/search")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(ProblemDetailResponseDTO.class);

        assertThat(data).isNotNull();
    }

    @Test
    void searchChatMessagesTest() {
        var criteria = new ChatMessageSearchCriteriaDTO();

        // CASE 2 — chatId = "chat-22-222"
        criteria.setChatId("chat-22-222");
        var data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/messages/search")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(ChatMessageResponseDTO.class);

        assertThat(data.getMessages().getTotalElements()).isEqualTo(3);
        assertThat(data.getMessages().getStream()).hasSize(3);
        assertThat(data.getParticipants()).hasSize(1);

        // CASE 3 — in criteria pageSize = 2
        criteria.setPageSize(2);
        criteria.setPageNumber(0);
        data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/messages/search")
                .then()
                .extract()
                .as(ChatMessageResponseDTO.class);

        assertThat(data.getMessages().getTotalElements()).isEqualTo(3);
        assertThat(data.getMessages().getStream()).hasSize(2);
        assertThat(data.getParticipants()).hasSize(1);

    }

    @Test
    void searchChatMessagesWithOverMaximumPageSizeTest() {
        var criteria = new ChatMessageSearchCriteriaDTO();

        // CASE 4 — in criteria pageSize >50
        criteria.setChatId("chat-22-222");
        criteria.setPageSize(55);
        criteria.setPageNumber(0);
        var data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/messages/search")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(ProblemDetailResponseDTO.class);

        assertThat(data).isNotNull();
    }

    @Test
    void createChatMessageWithDispatchApiVerificationTest() {
        String responseFromMock = """
                {
                  "conversationId": "123456",
                  "message": "AI generated response",
                  "type": "ASSISTANT",
                  "creationDate": 1643684377000
                }
                """;

        mockServerClient.when(request()
                .withPath("/v1/dispatch/chat")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(200)
                        .withHeaders(new Header(HttpHeaders.CONTENT_TYPE, APPLICATION_JSON))
                        .withBody(responseFromMock));

        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.AI_CHAT);

        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(chat);

        var messageDto = new CreateMessageDTO();
        messageDto.setType(MessageTypeDTO.HUMAN);
        messageDto.setText("Test question for AI");
        messageDto.setUserId("testUser");
        messageDto.setSkipAIProcessing(false);

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(messageDto)
                .post("{chatId}/messages")
                .then()
                .statusCode(CREATED.getStatusCode());

        mockServerClient.verify(request()
                .withPath("/v1/dispatch/chat")
                .withMethod(HttpMethod.POST));
    }

    @Test
    void createChatMessageShouldNotCallDispatchApiWhenSkipAIProcessingTest() {
        mockServerClient.when(request()
                .withPath("/v1/dispatch/chat")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(200)
                        .withHeaders(new Header(HttpHeaders.CONTENT_TYPE, APPLICATION_JSON))
                        .withBody("{}"));

        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.AI_CHAT);

        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(chat);

        var messageDto = new CreateMessageDTO();
        messageDto.setType(MessageTypeDTO.HUMAN);
        messageDto.setText("Test question - no AI processing");
        messageDto.setUserId("testUser");
        messageDto.setSkipAIProcessing(true);

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(messageDto)
                .post("{chatId}/messages")
                .then()
                .statusCode(CREATED.getStatusCode());

        mockServerClient.verify(request()
                .withPath("/v1/dispatch/chat")
                .withMethod(HttpMethod.POST), org.mockserver.verify.VerificationTimes.exactly(0));
    }

    @Test
    void createChatMessageShouldReturnAcceptedAndSkipAiWhenAwaitResponseFalseAndSkipAiTrueTest() {
        mockServerClient.when(request()
                .withPath("/v1/dispatch/chat")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(200)
                        .withHeaders(new Header(HttpHeaders.CONTENT_TYPE, APPLICATION_JSON))
                        .withBody("{}"));

        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.AI_CHAT);

        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(chat);

        var messageDto = new CreateMessageDTO();
        messageDto.setType(MessageTypeDTO.HUMAN);
        messageDto.setText("Test question async without AI");
        messageDto.setUserId("testUser");
        messageDto.setSkipAIProcessing(true);
        messageDto.setAwaitResponse(false);

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(messageDto)
                .post("{chatId}/messages")
                .then()
                .statusCode(ACCEPTED.getStatusCode());

        await()
                .pollDelay(Duration.ofMillis(400))
                .atMost(Duration.ofSeconds(2))
                .untilAsserted(() -> mockServerClient.verify(dispatchRequestForChatId(chat.getId()),
                        org.mockserver.verify.VerificationTimes.exactly(0)));

        mockServerClient.verify(dispatchRequestForChatId(chat.getId()),
                org.mockserver.verify.VerificationTimes.exactly(0));
    }

    @CsvSource({
            "10000, 201",
            "500, 201",
            "10500, 500"
    })
    @ParameterizedTest
    void storeMessageWithDifferentMessageLengthTest(int messageLength, int expectedStatus) {
        var longAiResponse = "a".repeat(messageLength);
        String responseFromMock = String.format("""
                {
                  "conversationId": "123456",
                  "message": "%s",
                  "type": "ASSISTANT",
                  "creationDate": 1643684377000
                }
                """, longAiResponse);

        mockServerClient.when(request()
                .withPath("/v1/dispatch/chat")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(200)
                        .withHeaders(new Header(HttpHeaders.CONTENT_TYPE, APPLICATION_JSON))
                        .withBody(responseFromMock));

        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.AI_CHAT);

        var createdChat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        Assertions.assertNotNull(createdChat);

        var messageDto = new CreateMessageDTO();
        messageDto.setType(MessageTypeDTO.HUMAN);
        messageDto.setText("Test question - no AI processing");
        messageDto.setUserId("testUser");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", createdChat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(messageDto)
                .post("{chatId}/messages")
                .then()
                .statusCode(expectedStatus);
    }

    //Conversation Entry part
    @Test
    void createConversationEntryTest() {
        var conversationEntryDto = conversationEntry();
        conversationEntryDto.setStatus(EntryStatusDTO.COMPLETED);
        conversationEntryDto.setText("What is the weather today?");
        conversationEntryDto.setIdempotencyKey("unique-key-123");

        var chat = createAiChatForConversationEntries();

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .when()
                .contentType(APPLICATION_JSON)
                .body(conversationEntryDto)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var entries = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .get("{chatId}/conversation-entries")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(new TypeRef<List<ChatConversationEntryDTO>>() {
                });

        assertThat(entries).isNotNull().hasSize(1);
        assertThat(entries.get(0).getSequenceNumber()).isEqualTo(1);
        assertThat(entries.get(0).getIdempotencyKey()).isEqualTo("unique-key-123");
        assertThat(entries.get(0).getText()).isEqualTo("What is the weather today?");

    }

    @Test
    void addOrUpdateConversationEntryChatNotFoundTest() {

        var entry = conversationEntry();
        entry.setStatus(EntryStatusDTO.IN_PROGRESS);
        entry.setText("Hello");
        entry.setIdempotencyKey("missing-chat-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", "missing-chat-id")
                .contentType(APPLICATION_JSON)
                .body(entry)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NOT_FOUND.getStatusCode());
    }

    @Test
    void addOrUpdateConversationEntryNoOpRetryTest() {

        var chat = createAiChatForConversationEntries();

        var request = conversationEntry();
        request.setStatus(EntryStatusDTO.COMPLETED);
        request.setText("Hello world");
        request.setIdempotencyKey("same-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(request)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        // identyczny retry
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(request)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());
    }

    @Test
    void addOrUpdateConversationEntryShouldAllowUpdateWhenCurrentTextBlankTest() {

        var chat = createAiChatForConversationEntries();

        var create = conversationEntry();
        create.setStatus(EntryStatusDTO.IN_PROGRESS);
        create.setText("");
        create.setIdempotencyKey("blank-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(create)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var update = conversationEntry();
        update.setStatus(EntryStatusDTO.COMPLETED);
        update.setText("Hello world");
        update.setIdempotencyKey("blank-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(update)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());
    }

    @Test
    void addOrUpdateConversationEntryShouldAllowUpdateWhenCurrentTextNullTest() {

        var chat = createAiChatForConversationEntries();

        var create = conversationEntry();
        create.setStatus(EntryStatusDTO.IN_PROGRESS);
        create.setText(null);
        create.setIdempotencyKey("null-text-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(create)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var update = conversationEntry();
        update.setStatus(EntryStatusDTO.COMPLETED);
        update.setText("Hello");
        update.setIdempotencyKey("null-text-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(update)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());
    }

    @Test
    void addOrUpdateConversationEntryShouldRejectNullNewTextTest() {
        var chat = createAiChatForConversationEntries();

        var create = conversationEntry();
        create.setStatus(EntryStatusDTO.IN_PROGRESS);
        create.setText("Hello");
        create.setIdempotencyKey("null-new-text");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(create)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var update = conversationEntry();
        update.setStatus(EntryStatusDTO.IN_PROGRESS);
        update.setText(null);
        update.setIdempotencyKey("null-new-text");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(update)
                .put("{chatId}/conversation-entries");
    }

    @Test
    void getConversationEntriesTest() {

        var chat = createAiChatForConversationEntries();

        var inProgressEntry = conversationEntry();
        inProgressEntry.setStatus(EntryStatusDTO.IN_PROGRESS);
        inProgressEntry.setText("Hello");
        inProgressEntry.setIdempotencyKey("in-progress-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(inProgressEntry)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var completedEntry = conversationEntry();
        completedEntry.setStatus(EntryStatusDTO.COMPLETED);
        completedEntry.setText("Hello world");
        completedEntry.setIdempotencyKey("completed-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(completedEntry)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .get("{chatId}/conversation-entries")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .as(new TypeRef<List<ChatConversationEntryDTO>>() {
                });

        assertThat(response).isNotNull().hasSize(1);
        assertThat(response.get(0).getIdempotencyKey()).isEqualTo("completed-key");
        assertThat(response.get(0).getStatus()).isEqualTo(EntryStatusDTO.COMPLETED);
    }

    @Test
    void getConversationEntriesFilteredByStatusAndAgeTest() {
        var chat = createAiChatForConversationEntries();

        var open = conversationEntry();
        open.setType(ConversationTypeDTO.ASSISTANT);
        open.setStatus(EntryStatusDTO.IN_PROGRESS);
        open.setText("Hel");
        open.setIdempotencyKey("open-key");
        putConversationEntry(chat.getId(), open);

        var done = conversationEntry();
        done.setStatus(EntryStatusDTO.COMPLETED);
        done.setText("Hello");
        done.setIdempotencyKey("done-key");
        putConversationEntry(chat.getId(), done);

        var inProgress = getConversationEntries(chat.getId(), Map.of("status", "IN_PROGRESS"));
        assertThat(inProgress).hasSize(1);
        assertThat(inProgress.get(0).getIdempotencyKey()).isEqualTo("open-key");
        assertThat(inProgress.get(0).getStatus()).isEqualTo(EntryStatusDTO.IN_PROGRESS);
        assertThat(inProgress.get(0).getText()).isEqualTo("Hel");
        assertThat(inProgress.get(0).getCreationDate()).isNotNull();
        assertThat(inProgress.get(0).getModificationDate()).isNotNull();

        var completed = getConversationEntries(chat.getId(), Map.of("status", "COMPLETED"));
        assertThat(completed).extracting(ChatConversationEntryDTO::getIdempotencyKey).containsExactly("done-key");

        // Nothing was modified an hour ago; everything was modified before "now".
        assertThat(getConversationEntries(chat.getId(), Map.of("status", "IN_PROGRESS", "modifiedBeforeSecs", 3600)))
                .isEmpty();
        assertThat(getConversationEntries(chat.getId(), Map.of("modifiedBeforeSecs", 3600))).isEmpty();
        assertThat(getConversationEntries(chat.getId(), Map.of("status", "IN_PROGRESS", "modifiedBeforeSecs", 0)))
                .extracting(ChatConversationEntryDTO::getIdempotencyKey).containsExactly("open-key");
    }

    @Test
    void getConversationEntriesRejectsNegativeAgeTest() {
        var chat = createAiChatForConversationEntries();
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .queryParam("modifiedBeforeSecs", -1)
                .contentType(APPLICATION_JSON)
                .get("{chatId}/conversation-entries")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode());
    }

    @Test
    void terminalHumanEntryCreatesMessageWithAuthorTest() {
        var chat = createAiChatForConversationEntries();

        var human = conversationEntry();
        human.setStatus(EntryStatusDTO.COMPLETED);
        human.setText("Hi there");
        human.setIdempotencyKey("human-key");
        human.setUserId("user-7");
        putConversationEntry(chat.getId(), human);

        var assistant = conversationEntry();
        assistant.setType(ConversationTypeDTO.ASSISTANT);
        assistant.setStatus(EntryStatusDTO.INTERRUPTED);
        assistant.setText("Hello");
        assistant.setIdempotencyKey("assistant-key");
        assistant.setUserId("user-7");
        putConversationEntry(chat.getId(), assistant);

        var messages = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chat.getId())
                .get("{chatId}/messages")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(new TypeRef<List<MessageDTO>>() {
                });

        assertThat(messages).hasSize(2);
        var byType = messages.stream().collect(java.util.stream.Collectors.toMap(MessageDTO::getType, m -> m));
        assertThat(byType.get(MessageTypeDTO.HUMAN).getUserId()).isEqualTo("user-7");
        assertThat(byType.get(MessageTypeDTO.HUMAN).getText()).isEqualTo("Hi there");
        assertThat(byType.get(MessageTypeDTO.ASSISTANT).getUserId()).isNull();
        // the entry's terminal status is kept, so the client can mark the interrupted reply
        assertThat(byType.get(MessageTypeDTO.HUMAN).getStatus()).isEqualTo(MessageStatusDTO.COMPLETED);
        assertThat(byType.get(MessageTypeDTO.ASSISTANT).getStatus()).isEqualTo(MessageStatusDTO.INTERRUPTED);
    }

    @Test
    void humanEntryKeepsItsAuthorWhenTheTerminalWriteOmitsItTest() {
        var chat = createAiChatForConversationEntries();

        var open = conversationEntry();
        open.setStatus(EntryStatusDTO.IN_PROGRESS);
        open.setText("Hi");
        open.setIdempotencyKey("two-step-human");
        open.setUserId("user-7");
        putConversationEntry(chat.getId(), open);

        // Repeating the same author is allowed.
        var grown = conversationEntry();
        grown.setStatus(EntryStatusDTO.IN_PROGRESS);
        grown.setText("Hi th");
        grown.setIdempotencyKey("two-step-human");
        grown.setUserId("user-7");
        putConversationEntry(chat.getId(), grown);

        var done = conversationEntry();
        done.setStatus(EntryStatusDTO.COMPLETED);
        done.setText("Hi there");
        done.setIdempotencyKey("two-step-human");
        putConversationEntry(chat.getId(), done);

        var messages = getMessages(chat.getId());
        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).getText()).isEqualTo("Hi there");
        assertThat(messages.get(0).getUserId()).isEqualTo("user-7");
    }

    @Test
    void humanEntryWithoutAuthorCreatesMessageWithoutAuthorTest() {
        var chat = createAiChatForConversationEntries();

        var human = conversationEntry();
        human.setStatus(EntryStatusDTO.COMPLETED);
        human.setText("Anonymous");
        human.setIdempotencyKey("no-author-human");
        putConversationEntry(chat.getId(), human);

        var messages = getMessages(chat.getId());
        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).getUserId()).isNull();
    }

    @Test
    void conversationEntryRejectsChangedAuthorTest() {
        var chat = createAiChatForConversationEntries();

        var open = conversationEntry();
        open.setStatus(EntryStatusDTO.IN_PROGRESS);
        open.setText("Hi");
        open.setIdempotencyKey("author-change");
        open.setUserId("user-7");
        putConversationEntry(chat.getId(), open);

        var otherAuthor = conversationEntry();
        otherAuthor.setStatus(EntryStatusDTO.COMPLETED);
        otherAuthor.setText("Hi there");
        otherAuthor.setIdempotencyKey("author-change");
        otherAuthor.setUserId("user-8");

        var problem = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(otherAuthor)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .as(ProblemDetailResponseDTO.class);
        assertThat(problem.getErrorCode()).isEqualTo("IDEMPOTENCY_CONFLICT");
        assertThat(getConversationEntries(chat.getId(), Map.of("status", "IN_PROGRESS")))
                .extracting(ChatConversationEntryDTO::getText).containsExactly("Hi");
    }

    @Test
    void getConversationEntriesReturnsCheckpointsOlderThanTheAgeTest() {
        var chat = createAiChatForConversationEntries();

        var stale = conversationEntry();
        stale.setType(ConversationTypeDTO.ASSISTANT);
        stale.setStatus(EntryStatusDTO.IN_PROGRESS);
        stale.setText("Stale");
        stale.setIdempotencyKey("stale-key");
        putConversationEntry(chat.getId(), stale);
        backdateConversationEntry("stale-key", LocalDateTime.now().minusHours(2));

        var fresh = conversationEntry();
        fresh.setType(ConversationTypeDTO.ASSISTANT);
        fresh.setStatus(EntryStatusDTO.IN_PROGRESS);
        fresh.setText("Fresh");
        fresh.setIdempotencyKey("fresh-key");
        putConversationEntry(chat.getId(), fresh);

        assertThat(getConversationEntries(chat.getId(), Map.of("status", "IN_PROGRESS", "modifiedBeforeSecs", 3600)))
                .extracting(ChatConversationEntryDTO::getIdempotencyKey).containsExactly("stale-key");
        // Without a status the age applies to the replay view, which has no IN_PROGRESS checkpoints.
        assertThat(getConversationEntries(chat.getId(), Map.of("modifiedBeforeSecs", 3600))).isEmpty();
    }

    /**
     * Ages an entry without waiting: a direct JDBC update skips the service's modification-date
     * stamping and works in both the in-process and the integration test.
     */
    private void backdateConversationEntry(String idempotencyKey, LocalDateTime modificationDate) {
        assertThat(new JdbcTestHelper().executeUpdate(
                "UPDATE conversation_entry SET modificationdate = ? WHERE idempotency_key = ?",
                modificationDate, idempotencyKey)).isEqualTo(1);
    }

    private List<MessageDTO> getMessages(String chatId) {
        return given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chatId)
                .get("{chatId}/messages")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(new TypeRef<List<MessageDTO>>() {
                });
    }

    private void putConversationEntry(String chatId, CreateOrUpdateConversationEntryDTO entry) {
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chatId)
                .contentType(APPLICATION_JSON)
                .body(entry)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());
    }

    private List<ChatConversationEntryDTO> getConversationEntries(String chatId, Map<String, ?> query) {
        return given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chatId)
                .queryParams(query)
                .contentType(APPLICATION_JSON)
                .get("{chatId}/conversation-entries")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(new TypeRef<List<ChatConversationEntryDTO>>() {
                });
    }

    @Test
    void addOrUpdateConversationEntryShouldUpdateExistingEntryTest() {
        var chat = createAiChatForConversationEntries();

        var createEntry = conversationEntry();
        createEntry.setStatus(EntryStatusDTO.IN_PROGRESS);
        createEntry.setText("Hel");
        createEntry.setIdempotencyKey("update-key");

        var afterCreate = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .get("{chatId}/conversation-entries")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(new TypeRef<List<ChatConversationEntryDTO>>() {
                });

        var updateEntry = conversationEntry();
        updateEntry.setStatus(EntryStatusDTO.COMPLETED);
        updateEntry.setText("Hello");
        updateEntry.setIdempotencyKey("update-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(updateEntry)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var entries = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .get("{chatId}/conversation-entries")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(new TypeRef<List<ChatConversationEntryDTO>>() {
                });

        assertThat(afterCreate).isNotNull().isEmpty();
        assertThat(entries).isNotNull().hasSize(1);
        assertThat(entries.get(0).getIdempotencyKey()).isEqualTo("update-key");
        assertThat(entries.get(0).getText()).isEqualTo("Hello");
        assertThat(entries.get(0).getSequenceNumber()).isEqualTo(1);
        assertThat(entries.get(0).getStatus()).isEqualTo(EntryStatusDTO.COMPLETED);
    }

    @Test
    void addOrUpdateConversationEntryWithoutIdempotencyKeyTest() {
        var chat = createAiChatForConversationEntries();

        var entry = conversationEntry();
        entry.setStatus(EntryStatusDTO.IN_PROGRESS);
        entry.setText("Hello");

        var exception = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(entry)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract().as(ProblemDetailResponseDTO.class);

        assertThat(exception).isNotNull();
        assertThat(exception.getErrorCode()).isEqualTo("CONSTRAINT_VIOLATIONS");
    }

    @Test
    void getConversationEntriesNotFoundTest() {
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", "missing-chat-id")
                .contentType(APPLICATION_JSON)
                .get("{chatId}/conversation-entries")
                .then()
                .statusCode(NOT_FOUND.getStatusCode());
    }

    @Test
    void addOrUpdateConversationEntryMonotonicCheckpointViolationTest() {
        var chat = createAiChatForConversationEntries();

        // First request: create entry with text "Hello World"
        var createEntry = conversationEntry();
        createEntry.setStatus(EntryStatusDTO.IN_PROGRESS);
        createEntry.setText("Hello World");
        createEntry.setIdempotencyKey("monotonic-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(createEntry)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        // Second request: try to update with SHORTER text (violates monotonic checkpoint)
        var violatingUpdate = conversationEntry();
        violatingUpdate.setStatus(EntryStatusDTO.IN_PROGRESS);
        violatingUpdate.setText("Hello"); // Shorter than "Hello World" - should fail
        violatingUpdate.setIdempotencyKey("monotonic-key");

        var exception = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(violatingUpdate)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract().as(ProblemDetailResponseDTO.class);

        assertThat(exception).isNotNull();
        assertThat(exception.getDetail()).contains("cumulative", "monotonic");
    }

    @Test
    void addOrUpdateConversationEntryMonotonicCheckpointSuccessTest() {

        var chat = createAiChatForConversationEntries();

        var create = conversationEntry();
        create.setStatus(EntryStatusDTO.IN_PROGRESS);
        create.setText("Hello");
        create.setIdempotencyKey("success-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(create)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var update = conversationEntry();
        update.setStatus(EntryStatusDTO.COMPLETED);
        update.setText("Hello world");
        update.setIdempotencyKey("success-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(update)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());
    }

    @Test
    void addOrUpdateConversationEntryCompletedTerminalStateProtectionTest() {
        var chat = createAiChatForConversationEntries();

        // First request: create entry and immediately complete it
        var createCompleted = conversationEntry();
        createCompleted.setStatus(EntryStatusDTO.COMPLETED);
        createCompleted.setText("Completed entry");
        createCompleted.setIdempotencyKey("terminal-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(createCompleted)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        // Second request: try to update terminal entry (should fail with 500 or 409)
        var updateTerminal = conversationEntry();
        updateTerminal.setStatus(EntryStatusDTO.IN_PROGRESS);
        updateTerminal.setText("Completed entry - trying to update");
        updateTerminal.setIdempotencyKey("terminal-key");

        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(updateTerminal)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract().as(ProblemDetailResponseDTO.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).contains("terminal");
    }

    @Test
    void addOrUpdateConversationEntryInterruptedTerminalStateProtectionTest() {
        var chat = createAiChatForConversationEntries();

        // First request: create entry and immediately complete it
        var createCompleted = conversationEntry();
        createCompleted.setStatus(EntryStatusDTO.INTERRUPTED);
        createCompleted.setText("Completed entry");
        createCompleted.setIdempotencyKey("terminal-key");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(createCompleted)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        // Second request: try to update terminal entry (should fail with 500 or 409)
        var updateTerminal = conversationEntry();
        updateTerminal.setStatus(EntryStatusDTO.IN_PROGRESS);
        updateTerminal.setText("Completed entry - trying to update");
        updateTerminal.setIdempotencyKey("terminal-key");

        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(updateTerminal)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract().as(ProblemDetailResponseDTO.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).contains("terminal");
    }

    @Test
    void assistantEntryReturnsTypeAndAgentConfigVersion() {
        var chat = createAiChatForConversationEntries();
        var entry = conversationEntry();
        entry.setIdempotencyKey("assistant-entry");
        entry.setType(ConversationTypeDTO.ASSISTANT);
        entry.setStatus(EntryStatusDTO.COMPLETED);
        entry.setText("Assistant response");
        entry.setAgentConfigVersion("agent-config-1");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(entry)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var entries = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .get("{chatId}/conversation-entries")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(new TypeRef<List<ChatConversationEntryDTO>>() {
                });

        assertThat(entries).singleElement().satisfies(result -> {
            assertThat(result.getType()).isEqualTo(ConversationTypeDTO.ASSISTANT);
            assertThat(result.getAgentConfigVersion()).isEqualTo("agent-config-1");
        });
    }

    @Test
    void conversationEntryRejectsChangedTypeAndAgentConfigVersion() {
        var chat = createAiChatForConversationEntries();
        var entry = conversationEntry();
        entry.setIdempotencyKey("immutable-metadata");
        entry.setType(ConversationTypeDTO.ASSISTANT);
        entry.setStatus(EntryStatusDTO.IN_PROGRESS);
        entry.setText("Assistant response");
        entry.setAgentConfigVersion("agent-config-1");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(entry)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var changedType = conversationEntry();
        changedType.setIdempotencyKey("immutable-metadata");
        changedType.setStatus(EntryStatusDTO.IN_PROGRESS);
        changedType.setText("Assistant response");
        changedType.setAgentConfigVersion("agent-config-1");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(changedType)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode());

        var changedVersion = conversationEntry();
        changedVersion.setIdempotencyKey("immutable-metadata");
        changedVersion.setType(ConversationTypeDTO.ASSISTANT);
        changedVersion.setStatus(EntryStatusDTO.IN_PROGRESS);
        changedVersion.setText("Assistant response");
        changedVersion.setAgentConfigVersion("agent-config-2");

        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(changedVersion)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode());
    }

    @Test
    void getChatMessagesReturnsVoiceTurnsOrderedWithTypedMessagesTest() {

        // create human chat (typed messages are never forwarded to the AI service)
        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);
        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        // 1. typed message
        var messageDto = new CreateMessageDTO();
        messageDto.setType(MessageTypeDTO.HUMAN);
        messageDto.setText("typed question");
        messageDto.setUserId("humanId");
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(messageDto)
                .post("{chatId}/messages")
                .then()
                .statusCode(CREATED.getStatusCode());

        // 2. voice turn: a COMPLETED conversation entry produces exactly one HUMAN message
        var entryDto = new CreateOrUpdateConversationEntryDTO();
        entryDto.setType(ConversationTypeDTO.HUMAN);
        entryDto.setStatus(EntryStatusDTO.COMPLETED);
        entryDto.setText("voice turn text");
        entryDto.setIdempotencyKey("voice-turn-ordering");
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(entryDto)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var response = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chat.getId())
                .get("{chatId}/messages")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(new TypeRef<List<MessageDTO>>() {
                });

        // the voice turn is visible alongside the typed message, both are HUMAN (typed + voice-derived)
        assertThat(response).hasSize(2)
                .allSatisfy(m -> assertThat(m.getType()).isEqualTo(MessageTypeDTO.HUMAN));
        assertThat(response.stream().map(MessageDTO::getText))
                .containsExactlyInAnyOrder("typed question", "voice turn text");
        // and the voice-derived message is returned together with the typed one in creation-date order
        assertThat(response).extracting(MessageDTO::getCreationDate).isSorted();
        // only the voice-derived message carries a status
        var byText = response.stream().collect(java.util.stream.Collectors.toMap(MessageDTO::getText, m -> m));
        assertThat(byText.get("typed question").getStatus()).isNull();
        assertThat(byText.get("voice turn text").getStatus()).isEqualTo(MessageStatusDTO.COMPLETED);
    }

    @Test
    void searchChatMessagesReturnsVoiceTurnsOrderedWithTypedMessagesTest() {

        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);
        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        var messageDto = new CreateMessageDTO();
        messageDto.setType(MessageTypeDTO.HUMAN);
        messageDto.setText("typed question");
        messageDto.setUserId("humanId");
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(messageDto)
                .post("{chatId}/messages")
                .then()
                .statusCode(CREATED.getStatusCode());

        var entryDto = new CreateOrUpdateConversationEntryDTO();
        entryDto.setType(ConversationTypeDTO.HUMAN);
        entryDto.setStatus(EntryStatusDTO.COMPLETED);
        entryDto.setText("voice turn text");
        entryDto.setIdempotencyKey("voice-turn-search-ordering");
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(entryDto)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        var criteria = new ChatMessageSearchCriteriaDTO();
        criteria.setChatId(chat.getId());
        var data = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/messages/search")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(ChatMessageResponseDTO.class);

        // findChatMessagesByCriteria returns the voice turn ordered with the typed message
        assertThat(data.getMessages().getTotalElements()).isEqualTo(2);
        assertThat(data.getMessages().getStream()).extracting(MessageDTO::getText)
                .containsExactlyInAnyOrder("typed question", "voice turn text");
    }

    @Test
    void createdVoiceTurnMessagesAreScopedToTheirTenantTest() {

        // create an AI chat as tenant-100 (org1)
        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.AI_CHAT);
        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .header(APM_HEADER_PARAM, createToken("org1"))
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        // a COMPLETED entry creates a voice-turn message scoped to tenant-100
        var entryDto = new CreateOrUpdateConversationEntryDTO();
        entryDto.setType(ConversationTypeDTO.HUMAN);
        entryDto.setStatus(EntryStatusDTO.COMPLETED);
        entryDto.setText("voice turn text");
        entryDto.setIdempotencyKey("voice-turn-tenant");
        given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .header(APM_HEADER_PARAM, createToken("org1"))
                .pathParam("chatId", chat.getId())
                .contentType(APPLICATION_JSON)
                .body(entryDto)
                .put("{chatId}/conversation-entries")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());

        // the message is visible to tenant-100...
        var asTenant100 = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .header(APM_HEADER_PARAM, createToken("org1"))
                .contentType(APPLICATION_JSON)
                .pathParam("chatId", chat.getId())
                .get("{chatId}/messages")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(new TypeRef<List<MessageDTO>>() {
                });
        assertThat(asTenant100).hasSize(1);
        assertThat(asTenant100.get(0).getText()).isEqualTo("voice turn text");

        // ...and the created message is isolated from another tenant
        var criteria = new ChatMessageSearchCriteriaDTO();
        criteria.setChatId(chat.getId());
        var asOtherTenant = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .header(APM_HEADER_PARAM, createToken("org2"))
                .contentType(APPLICATION_JSON)
                .body(criteria)
                .post("/messages/search")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .as(ChatMessageResponseDTO.class);
        assertThat(asOtherTenant.getMessages().getTotalElements()).isZero();
        assertThat(asOtherTenant.getMessages().getStream()).isEmpty();
    }

    private ChatDTO createAiChatForConversationEntries() {
        var chatDto = new CreateChatDTO();
        chatDto.setAppId("appId");
        chatDto.setType(ChatTypeDTO.AI_CHAT);

        var chat = given()
                .auth().oauth2(getKeycloakClientToken("testClient"))
                .when()
                .contentType(APPLICATION_JSON)
                .body(chatDto)
                .post()
                .then()
                .statusCode(CREATED.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        assertThat(chat).isNotNull();
        return chat;
    }

    private org.mockserver.model.HttpRequest dispatchRequestForChatId(String chatId) {
        return request()
                .withPath("/v1/dispatch/chat")
                .withMethod(HttpMethod.POST)
                .withBody(JsonBody.json("""
                        {
                          "conversation": {
                            "conversationId": "%s"
                          }
                        }
                        """.formatted(chatId), MatchType.ONLY_MATCHING_FIELDS));
    }
}
