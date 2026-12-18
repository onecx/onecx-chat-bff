package org.tkit.onecx.chat.bff.rs.controllers;

import static io.restassured.RestAssured.given;
import static jakarta.ws.rs.core.MediaType.APPLICATION_JSON;
import static jakarta.ws.rs.core.Response.Status.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockserver.model.HttpRequest.request;
import static org.mockserver.model.HttpResponse.response;

import java.util.ArrayList;
import java.util.List;

import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.core.HttpHeaders;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockserver.client.MockServerClient;
import org.mockserver.model.Header;
import org.mockserver.model.JsonBody;
import org.mockserver.model.MediaType;
import org.openapi.quarkus.onecx.user.profile.svc.v1.client.model.UserProfileAbstract;
import org.openapi.quarkus.onecx.user.profile.svc.v1.client.model.UserProfileAbstractCriteria;
import org.openapi.quarkus.onecx.user.profile.svc.v1.client.model.UserProfilePageResult;
import org.tkit.onecx.chat.bff.rs.AbstractTest;
import org.tkit.quarkus.log.cdi.LogService;

import gen.org.tkit.onecx.chat.bff.rs.internal.model.*;
import gen.org.tkit.onecx.chat.clients.model.*;
import gen.org.tkit.onecx.permission.model.ProblemDetailResponse;
import io.quarkiverse.mockserver.test.InjectMockServerClient;
import io.quarkus.test.common.http.TestHTTPEndpoint;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.keycloak.client.KeycloakTestClient;
import io.restassured.common.mapper.TypeRef;

@QuarkusTest
@LogService
@TestHTTPEndpoint(ChatRestController.class)
class ChatRestControllerTest extends AbstractTest {

    @InjectMockServerClient
    public MockServerClient mockServerClient;

    KeycloakTestClient keycloakTestClient = new KeycloakTestClient();

    static final String MOCK_ID = "MOCK";
    static final String MOCK_ID_SECONDARY = "MOCK_SECONDARY";
    static final String MOCK_USER_PROFILE = "MOCK_USER_PROFILE";

    static final String USERNAME_TOKEN = "apm-username";

    @BeforeEach
    void resetExpectation() {
        try {
            mockServerClient.clear(MOCK_ID);
            mockServerClient.clear(MOCK_ID_SECONDARY);
            mockServerClient.clear(MOCK_USER_PROFILE);
        } catch (Exception _) {
            // mockid not existing
        }
    }

    private UserProfileAbstract createUserProfile(String userId, String displayName, String email) {
        UserProfileAbstract profile = new UserProfileAbstract();
        profile.setUserId(userId);
        profile.setDisplayName(displayName);
        profile.setEmailAddress(email);
        return profile;
    }

    private UserProfilePageResult createUserProfilePageResult(UserProfileAbstract profile) {
        UserProfilePageResult result = new UserProfilePageResult();
        result.setStream(List.of(profile));
        result.setSize(1);
        result.setNumber(0);
        result.setTotalElements(1L);
        result.setTotalPages(1L);
        return result;
    }

    @Test
    void getChatChatByIdTest() {
        var chatId = "id";

        ChatDTO chatDTO = new ChatDTO();
        chatDTO.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);

        mockServerClient
                .when(request()
                        .withPath("/internal/chats/" + chatId)
                        .withMethod(HttpMethod.GET))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withHeaders(new Header(HttpHeaders.CONTENT_TYPE, APPLICATION_JSON))
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(chatDTO)));

        var res = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .get("{id}")
                .then()
                .statusCode(OK.getStatusCode())
                .contentType(APPLICATION_JSON)
                .extract()
                .body().as(ChatDTO.class);

        assertThat(res).isNotNull();
        assertThat(res.getType()).isEqualTo((ChatTypeDTO.HUMAN_DIRECT_CHAT));
    }

    @Test
    void getChatByIdShouldPropagateUserAuthorizationHeader() {
        var chatId = "id-user-auth";
        var userToken = keycloakClient.getAccessToken(ADMIN);
        var userAuthorizationHeader = "Bearer " + userToken;
        var principalToken = createToken(ADMIN, "org1");

        ChatDTO chatDTO = new ChatDTO();
        chatDTO.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);

        mockServerClient
                .when(request()
                        .withPath("/internal/chats/" + chatId)
                        .withMethod(HttpMethod.GET)
                        .withHeader("UserAuthorization", userAuthorizationHeader)
                        .withHeader(APM_HEADER_PARAM, principalToken))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withHeaders(new Header(HttpHeaders.CONTENT_TYPE, APPLICATION_JSON))
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(chatDTO)));

        var res = given()
                .when()
                .auth().oauth2(userToken)
                .header(USERNAME_TOKEN, ADMIN)
                .header(APM_HEADER_PARAM, principalToken)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .get("{id}")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        assertThat(res).isNotNull();
        assertThat(res.getType()).isEqualTo(ChatTypeDTO.HUMAN_DIRECT_CHAT);
    }

    @Test
    void getChatById_shouldReturnBadRequest() {
        var chatId = "id";

        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId)
                .withMethod(HttpMethod.GET))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .get("{id}")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());
    }

    @Test
    void addParticipantTest() {
        var chatId = "id";
        AddParticipant addParticipant = new AddParticipant();
        addParticipant.setUserId("userId");
        addParticipant.setType(ParticipantType.HUMAN);
        addParticipant.setUserName("user1");
        addParticipant.setEmail("user1@test.com");

        AddParticipantDTO addParticipantDTO = new AddParticipantDTO();
        addParticipantDTO.setUserName("user1");
        addParticipantDTO.setUserId("userId");
        addParticipantDTO.setType(ParticipantTypeDTO.HUMAN);

        UserProfileAbstract userProfile = createUserProfile("userId", "user1", "user1@test.com");
        UserProfilePageResult userProfilePageResult = createUserProfilePageResult(userProfile);

        mockServerClient.when(request()
                .withPath("/v1/userProfile/search")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_USER_PROFILE)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(userProfilePageResult)));

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/participants")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(addParticipant)));

        var res = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .header(APM_HEADER_PARAM, createToken(ADMIN, "org1"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .body(addParticipantDTO)
                .post("/{id}/participants")
                .then()
                .statusCode(OK.getStatusCode())
                .extract();

        assertThat(res).isNotNull();
    }

    @Test
    void addParticipantShouldReturnBadRequest() {
        var chatId = "id";

        AddParticipantDTO addParticipantDTO = new AddParticipantDTO();
        addParticipantDTO.setUserId("user1");
        addParticipantDTO.setType(ParticipantTypeDTO.HUMAN);

        UserProfileAbstract userProfile = createUserProfile("userId", "user1", "user1@test.com");
        UserProfilePageResult userProfilePageResult = createUserProfilePageResult(userProfile);

        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        mockServerClient.when(request()
                .withPath("/v1/userProfile/search")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_USER_PROFILE)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(userProfilePageResult)));

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/participants")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .header(APM_HEADER_PARAM, createToken(ADMIN, "org1"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .body(addParticipantDTO)
                .post("/{id}/participants")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());
    }

    @Test
    void createChatTest() {

        CreateChatDTO createChatDTO = new CreateChatDTO();
        createChatDTO.setType(ChatTypeDTO.AI_CHAT);
        createChatDTO.setId("chat-id");
        createChatDTO.setAppId("app-2");

        Chat chat = new Chat();
        chat.setType(ChatType.AI_CHAT);
        chat.setId("chat-id");
        chat.setAppId("app-2");

        UserProfileAbstract creatorProfile = createUserProfile(ADMIN, "Alice User", "alice@test.com");
        UserProfilePageResult creatorProfilePageResult = createUserProfilePageResult(creatorProfile);

        mockServerClient.when(request()
                .withPath("/v1/userProfile/search")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_USER_PROFILE)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(creatorProfilePageResult)));

        mockServerClient.when(request()
                .withPath("/internal/chats")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(chat)));

        var res = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(APM_HEADER_PARAM, createToken(ADMIN, "org1"))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .body(createChatDTO)
                .post()
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        assertThat(res).isNotNull();
        assertThat(res.getType()).isEqualTo(ChatTypeDTO.AI_CHAT);
        assertThat(res.getId()).isEqualTo("chat-id");
        assertThat(res.getAppId()).isEqualTo("app-2");
    }

    @Test
    void createChatShouldReturnBadRequest() {
        CreateChatDTO createChatDTO = new CreateChatDTO();
        createChatDTO.setType(ChatTypeDTO.AI_CHAT);
        createChatDTO.setId("chat-id");
        createChatDTO.setAppId("app-2");

        UserProfileAbstract creatorProfile = createUserProfile("alice", "Alice User", "alice@test.com");
        UserProfilePageResult creatorProfilePageResult = createUserProfilePageResult(creatorProfile);

        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        mockServerClient.when(request()
                .withPath("/v1/userProfile/search")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_USER_PROFILE)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(creatorProfilePageResult)));

        mockServerClient.when(request()
                .withPath("/internal/chats")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .header(APM_HEADER_PARAM, createToken(ADMIN, "org1"))
                .contentType(APPLICATION_JSON)
                .body(createChatDTO)
                .post()
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());
    }

    @Test
    void createChatMessageTest() {
        var chatId = "id";

        CreateMessageDTO createMessageDTO = new CreateMessageDTO();
        createMessageDTO.setType(MessageTypeDTO.HUMAN);

        Participant participant = new Participant();
        participant.setType(ParticipantType.HUMAN);
        participant.setUserName("user1");
        Participant participant2 = new Participant();
        participant2.setType(ParticipantType.ASSISTANT);
        participant2.setUserName("user2");
        List<Participant> participants = new ArrayList<>();
        participants.add(participant);
        participants.add(participant2);

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/messages")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(CREATED.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON));

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/participants")
                .withMethod(HttpMethod.GET))
                .withId(MOCK_ID_SECONDARY)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(participants)));

        var res = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .body(createMessageDTO)
                .post("/{id}/messages")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .body()
                .as(MessageDTO.class);

        assertThat(res).isNotNull();
    }

    @Test
    void createChatMessageShouldReturnBadRequest() {

        var chatId = "id";

        CreateMessageDTO createMessageDTO = new CreateMessageDTO();
        createMessageDTO.setType(MessageTypeDTO.HUMAN);

        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/messages")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .body(createMessageDTO)
                .post("/{id}/messages")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());
    }

    @Test
    void getChatMessagesShouldReturnBadRequestWhenCallingGetParticipants() {
        var chatId = "id";

        CreateMessageDTO createMessageDTO = new CreateMessageDTO();
        createMessageDTO.setType(MessageTypeDTO.HUMAN);

        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/messages")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(CREATED.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON));

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/participants")
                .withMethod(HttpMethod.GET))
                .withId(MOCK_ID_SECONDARY)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .body(createMessageDTO)
                .post("/{id}/messages")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());
    }

    @Test
    void deleteChatTest() {
        var chatId = "id";

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId)
                .withMethod(HttpMethod.DELETE))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(NO_CONTENT.getStatusCode()));

        given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .pathParam("id", chatId)
                .delete("{id}")
                .then()
                .statusCode(NO_CONTENT.getStatusCode());
    }

    @Test
    void deleteChatShouldReturnBadRequest() {

        var chatId = "id";

        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId)
                .withMethod(HttpMethod.DELETE))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .delete("{id}")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());
    }

    @Test
    void getChatMessagesTest() {
        var chatId = "id";

        Message message = new Message();
        message.setType(MessageType.HUMAN);
        message.setId("msg1");
        message.setText("message1");

        Message message2 = new Message();
        message2.setType(MessageType.ASSISTANT);
        message2.setId("msg2");
        message2.setText("message2");
        message2.setStatus(MessageStatus.INTERRUPTED);

        List<Message> messages = new ArrayList<>();
        messages.add(message);
        messages.add(message2);

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/messages")
                .withMethod(HttpMethod.GET))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(messages)));

        var res = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .pathParam("id", chatId)
                .get("/{id}/messages")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .body()
                .as(new TypeRef<List<MessageDTO>>() {
                });

        assertThat(res).isNotNull().isNotEmpty().hasSize(2);
        assertThat(res.get(0).getType()).isEqualTo(MessageTypeDTO.HUMAN);
        assertThat(res.get(0).getStatus()).isNull();
        assertThat(res.get(1).getType()).isEqualTo(MessageTypeDTO.ASSISTANT);
        assertThat(res.get(1).getStatus()).isEqualTo(MessageStatusDTO.INTERRUPTED);
    }

    @Test
    void getChatMessagesShouldReturnBadRequest() {

        var chatId = "id";

        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/messages")
                .withMethod(HttpMethod.GET))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .get("/{id}/messages")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());
    }

    @Test
    void getChatParticipantsTest() {
        var chatId = "id";

        Participant participant = new Participant();
        participant.setType(ParticipantType.HUMAN);

        Participant participant2 = new Participant();
        participant2.setType(ParticipantType.ASSISTANT);

        List<Participant> participants = new ArrayList<>();
        participants.add(participant);
        participants.add(participant2);

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/participants")
                .withMethod(HttpMethod.GET))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(participants)));

        var res = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .pathParam("id", chatId)
                .get("/{id}/participants")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .body().as(new TypeRef<List<ParticipantDTO>>() {
                });

        assertThat(res).isNotNull().isNotEmpty().hasSize(2);
        assertThat(res.get(0).getType()).isEqualTo(ParticipantTypeDTO.HUMAN);
        assertThat(res.get(1).getType()).isEqualTo(ParticipantTypeDTO.ASSISTANT);
    }

    @Test
    void getChatParticipantsShouldReturnBadRequest() {

        var chatId = "id";

        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId + "/participants")
                .withMethod(HttpMethod.GET))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .get("/{id}/participants")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());
    }

    @Test
    void getChatsTest() {

        ChatDTO chatDTO = new ChatDTO();
        chatDTO.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);

        List<ChatDTO> chatDTOList = new ArrayList<>();
        chatDTOList.add(chatDTO);

        ChatPageResultDTO chatPageResultDTO = new ChatPageResultDTO();
        chatPageResultDTO.setNumber(2);
        chatPageResultDTO.setSize(5);
        chatPageResultDTO.setStream(chatDTOList);

        mockServerClient.when(request()
                .withPath("/internal/chats")
                .withMethod(HttpMethod.GET))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(chatPageResultDTO)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .queryParam("pageNumber", 2)
                .queryParam("pageSize", 5)
                .get()
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .body().as(ChatPageResultDTO.class);

        assertThat(response).isNotNull();
        assertThat(response.getNumber()).isEqualTo(2);
        assertThat(response.getSize()).isEqualTo(5);
        assertThat(response.getStream()).isNotNull().hasSize(1);

    }

    @Test
    void getChatsShouldReturnBadRequest() {
        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        ChatPageResultDTO chatPageResultDTO = new ChatPageResultDTO();
        chatPageResultDTO.setNumber(2);
        chatPageResultDTO.setSize(5);

        mockServerClient.when(request()
                .withPath("/internal/chats")
                .withMethod(HttpMethod.GET))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .queryParam("pageNumber", 2)
                .queryParam("pageSize", 5)
                .get()
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());

    }

    @Test
    void searchChatsTest() {
        ChatDTO chatDTO = new ChatDTO();
        chatDTO.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);

        List<ChatDTO> chatDTOList = new ArrayList<>();
        chatDTOList.add(chatDTO);

        ChatPageResultDTO chatPageResultDTO = new ChatPageResultDTO();
        chatPageResultDTO.setNumber(2);
        chatPageResultDTO.setSize(5);
        chatPageResultDTO.setStream(chatDTOList);

        ChatSearchCriteriaDTO chatSearchCriteriaDTO = new ChatSearchCriteriaDTO();
        chatSearchCriteriaDTO.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);

        mockServerClient.when(request()
                .withPath("/internal/chats/search")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(chatPageResultDTO)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .body(chatSearchCriteriaDTO)
                .post("/search")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .body().as(ChatPageResultDTO.class);

        assertThat(response).isNotNull();
        assertThat(response.getStream()).isNotNull().hasSize(1);
        assertThat(response.getStream().get(0).getType()).isEqualTo(ChatTypeDTO.HUMAN_DIRECT_CHAT);

    }

    @Test
    void searchChatsShouldReturnBadRequest() {
        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        ChatSearchCriteriaDTO chatSearchCriteriaDTO = new ChatSearchCriteriaDTO();
        chatSearchCriteriaDTO.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);

        mockServerClient.when(request()
                .withPath("/internal/chats/search")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .body(chatSearchCriteriaDTO)
                .post("/search")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());
    }

    @Test
    void searchChatMessagesTest() {
        ChatDTO chatDTO = new ChatDTO();
        chatDTO.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);
        chatDTO.setId(MOCK_ID);

        ParticipantDTO participantDTO = new ParticipantDTO();
        participantDTO.setType(ParticipantTypeDTO.HUMAN);
        participantDTO.setUserName("user1");
        List<ParticipantDTO> participantDTOList = new ArrayList<>();
        participantDTOList.add(participantDTO);
        chatDTO.setParticipants(participantDTOList);

        MessageDTO messageDTO = new MessageDTO();
        messageDTO.setType(MessageTypeDTO.HUMAN);
        messageDTO.setText("Hello");
        messageDTO.setId("msg1");
        List<MessageDTO> messages = new ArrayList<>();
        messages.add(messageDTO);

        ChatMessageResponseDTO chatMessageResponseDTO = new ChatMessageResponseDTO();
        MessagePageResultDTO messagePageResultDTO = new MessagePageResultDTO();
        messagePageResultDTO.setNumber(2);
        messagePageResultDTO.setSize(5);
        messagePageResultDTO.setStream(messages);
        chatMessageResponseDTO.setParticipants(participantDTOList);
        chatMessageResponseDTO.setMessages(messagePageResultDTO);

        ChatMessageSearchCriteriaDTO chatMessageSearchCriteriaDTO = new ChatMessageSearchCriteriaDTO();
        chatMessageSearchCriteriaDTO.setChatId(MOCK_ID);

        mockServerClient.when(request()
                .withPath("/internal/chats/messages/search")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(chatMessageResponseDTO)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .body(chatMessageSearchCriteriaDTO)
                .post("/messages/search")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .body().as(ChatMessageResponseDTO.class);

        assertThat(response).isNotNull();
        assertThat(response.getMessages().getStream()).isNotNull().hasSize(1);
        assertThat(response.getMessages().getStream().get(0).getType()).isEqualTo(MessageTypeDTO.HUMAN);
        assertThat(response.getParticipants()).isNotNull().hasSize(1);
        assertThat(response.getParticipants().get(0).getType()).isEqualTo(ParticipantTypeDTO.HUMAN);
        assertThat(response.getParticipants().get(0).getUserName()).isEqualTo("user1");
    }

    @Test
    void searchChatMessagesShouldReturnBadRequest() {

        ChatMessageSearchCriteriaDTO chatMessageSearchCriteriaDTO = new ChatMessageSearchCriteriaDTO();

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .body(chatMessageSearchCriteriaDTO)
                .post("/messages/search")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
    }

    @Test
    void updateChatTest() {
        var chatId = "id";

        UpdateChatDTO updateChatDTO = new UpdateChatDTO();
        updateChatDTO.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);

        Chat chat = new Chat();
        chat.setType(ChatType.HUMAN_DIRECT_CHAT);

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId)
                .withMethod(HttpMethod.PUT))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(chat)));

        var res = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .body(updateChatDTO)
                .put("{id}")
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .body()
                .as(ChatDTO.class);

        assertThat(res).isNotNull();
        assertThat(res.getType()).isEqualTo(ChatTypeDTO.HUMAN_DIRECT_CHAT);
    }

    @Test
    void updateChatShouldReturnBadRequest() {
        var chatId = "id";

        UpdateChatDTO updateChatDTO = new UpdateChatDTO();
        updateChatDTO.setType(ChatTypeDTO.HUMAN_DIRECT_CHAT);

        ProblemDetailResponse problemDetailResponse = new ProblemDetailResponse();
        problemDetailResponse.setErrorCode(String.valueOf(BAD_REQUEST.getStatusCode()));
        problemDetailResponse.setDetail("Bad Request");

        mockServerClient.when(request()
                .withPath("/internal/chats/" + chatId)
                .withMethod(HttpMethod.PUT))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(BAD_REQUEST.getStatusCode())
                        .withBody(JsonBody.json(problemDetailResponse)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .body(updateChatDTO)
                .put("{id}")
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponse.class);

        assertThat(response).isNotNull();
        assertThat(response.getDetail()).isEqualTo("Bad Request");
        assertThat(Integer.valueOf(response.getErrorCode())).isEqualTo(BAD_REQUEST.getStatusCode());
    }

    @Test
    void createChatShouldReturnBadRequestWhenUserProfileNotFound() {
        CreateChatDTO createChatDTO = new CreateChatDTO();
        createChatDTO.setType(ChatTypeDTO.AI_CHAT);
        createChatDTO.setId("chat-id");
        createChatDTO.setAppId("app-2");

        UserProfilePageResult emptyResult = new UserProfilePageResult();
        emptyResult.setStream(List.of());
        emptyResult.setSize(0);
        emptyResult.setNumber(0);
        emptyResult.setTotalElements(0L);
        emptyResult.setTotalPages(0L);

        mockServerClient.when(request()
                .withPath("/v1/userProfile/search")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_USER_PROFILE)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(emptyResult)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .header(APM_HEADER_PARAM, createToken(ADMIN, "org1"))
                .contentType(APPLICATION_JSON)
                .body(createChatDTO)
                .post()
                .then()
                .statusCode(NOT_FOUND.getStatusCode())
                .extract()
                .body().as(ProblemDetailResponseDTO.class);

        assertThat(response).isNotNull();
        assertThat(response.getErrorCode()).isEqualTo("NO_PROFILE_FOUND");
    }

    @Test
    void createChatShouldReturnInternalServerErrorWhenUserProfileServiceFails() {
        CreateChatDTO createChatDTO = new CreateChatDTO();
        createChatDTO.setType(ChatTypeDTO.AI_CHAT);
        createChatDTO.setId("chat-id");
        createChatDTO.setAppId("app-2");

        mockServerClient.when(request()
                .withPath("/v1/userProfile/search")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_USER_PROFILE)
                .respond(httpRequest -> response().withStatusCode(INTERNAL_SERVER_ERROR.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .header(APM_HEADER_PARAM, createToken(ADMIN, "org1"))
                .contentType(APPLICATION_JSON)
                .body(createChatDTO)
                .post()
                .then()
                .statusCode(BAD_REQUEST.getStatusCode())
                .extract();

        assertThat(response).isNotNull();
    }

    @Test
    void addParticipantShouldReturnBadRequestWhenUserProfileNotFound() {
        var chatId = "id";

        AddParticipantDTO addParticipantDTO = new AddParticipantDTO();
        addParticipantDTO.setUserName("nonexistent");
        addParticipantDTO.setType(ParticipantTypeDTO.HUMAN);
        addParticipantDTO.setUserId("userId");

        UserProfilePageResult emptyResult = new UserProfilePageResult();
        emptyResult.setStream(List.of());
        emptyResult.setSize(0);
        emptyResult.setNumber(0);
        emptyResult.setTotalElements(0L);
        emptyResult.setTotalPages(0L);

        mockServerClient.when(request()
                .withPath("/v1/userProfile/search")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_USER_PROFILE)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(emptyResult)));

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .header(APM_HEADER_PARAM, createToken(ADMIN, "org1"))
                .contentType(APPLICATION_JSON)
                .pathParam("id", chatId)
                .body(addParticipantDTO)
                .post("/{id}/participants")
                .then()
                .statusCode(NOT_FOUND.getStatusCode())
                .extract().as(ProblemDetailResponseDTO.class);

        assertThat(response).isNotNull();
        assertThat(response.getErrorCode()).isEqualTo("NO_PROFILE_FOUND");
    }

    @Test
    void createChatWithParticipantsAndCreatorInList() {

        CreateChatDTO createChatDTO = new CreateChatDTO();
        createChatDTO.setType(ChatTypeDTO.AI_CHAT);
        createChatDTO.setId("chat-id");
        createChatDTO.setAppId("app-2");

        createChatDTO.setParticipants(List.of("bob@test.com"));

        Chat chat = new Chat();
        chat.setType(ChatType.AI_CHAT);
        chat.setId("chat-id");
        chat.setAppId("app-2");

        Participant updatedCreatorParticipant = new Participant();
        updatedCreatorParticipant.setUserId("alice");
        updatedCreatorParticipant.setUserName("Alice User");
        updatedCreatorParticipant.setEmail("alice@test.com");
        updatedCreatorParticipant.setType(ParticipantType.HUMAN);

        Participant participant = new Participant();
        participant.setUserId("bob");
        participant.setUserName("Bob User");
        participant.setEmail("bob@test.com");
        participant.setType(ParticipantType.HUMAN);

        chat.setParticipants(List.of(updatedCreatorParticipant, participant));

        UserProfileAbstract creatorProfile = createUserProfile("alice", "Alice User", "alice@test.com");
        UserProfilePageResult creatorProfilePageResult = createUserProfilePageResult(creatorProfile);

        UserProfileAbstract participantProfile = createUserProfile("bob", "Bob User", "bob@test.com");
        UserProfilePageResult participantProfilePageResult = createUserProfilePageResult(participantProfile);

        mockServerClient.when(request()
                .withPath("/v1/userProfile/search")
                .withMethod(HttpMethod.POST)
                .withBody(JsonBody.json(new UserProfileAbstractCriteria().userIds(List.of("alice")))))
                .withId(MOCK_USER_PROFILE)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(creatorProfilePageResult)));

        mockServerClient.when(request()
                .withPath("/v1/userProfile/search")
                .withMethod(HttpMethod.POST)
                .withBody(JsonBody.json(new UserProfileAbstractCriteria().emailAddresses(List.of("bob@test.com")))))
                .withId("mock-user-profile-bob")
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(participantProfilePageResult)));

        mockServerClient.when(request()
                .withPath("/internal/chats")
                .withMethod(HttpMethod.POST))
                .withId(MOCK_ID)
                .respond(httpRequest -> response().withStatusCode(OK.getStatusCode())
                        .withContentType(MediaType.APPLICATION_JSON)
                        .withBody(JsonBody.json(chat)));

        var res = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .header(APM_HEADER_PARAM, createToken(ADMIN, "org1"))
                .contentType(APPLICATION_JSON)
                .body(createChatDTO)
                .post()
                .then()
                .statusCode(OK.getStatusCode())
                .extract()
                .body().as(ChatDTO.class);

        assertThat(res).isNotNull();
        assertThat(res.getType()).isEqualTo(ChatTypeDTO.AI_CHAT);
        assertThat(res.getId()).isEqualTo("chat-id");
        assertThat(res.getAppId()).isEqualTo("app-2");
        assertThat(res.getParticipants()).hasSize(2);
    }

    @Test
    void removeParticipantThrowsExceptionTest() {
        //adjust test when participant removal in SVC will be implemented in Controller
        String chatId = "testChatId";
        String participantId = "testParticipantId";

        var response = given()
                .when()
                .auth().oauth2(keycloakClient.getAccessToken(ADMIN))
                .header(USERNAME_TOKEN, ADMIN)
                .header(APM_HEADER_PARAM, createToken(ADMIN, "org1"))
                .delete("/{chatId}/participants/{participantId}", chatId, participantId)
                .then()
                .statusCode(500);

        assertThat(response).isNotNull();
    }
}
