package iteration1;

import io.restassured.RestAssured;
import io.restassured.filter.log.RequestLoggingFilter;
import io.restassured.filter.log.ResponseLoggingFilter;
import io.restassured.http.ContentType;
import org.apache.hc.core5.http.HttpStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.hamcrest.Matchers;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static io.restassured.RestAssured.given;

public class CreateUserTest {
    @BeforeAll
    public static void setupRestAssured() {
        RestAssured.filters(
                List.of(new RequestLoggingFilter(),
                        new ResponseLoggingFilter()));
    }

    @Test
    public void adminCanCreateUserWithCorrectData() {
        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic YWRtaW46YWRtaW4=")
                .body("""
                        {
                          "username": "kate100",
                          "password": "Kate1000$!",
                          "role": "USER"
                        }
                        """)
                .post("http://localhost:4111/api/v1/admin/users")
                .then()
                .assertThat()
                .statusCode(HttpStatus.SC_CREATED)
                .body("username", Matchers.equalTo("kate100"))
                .body("password", Matchers.not(Matchers.equalTo("Kate1000$!")))
                .body("role", Matchers.equalTo("USER"));

        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .auth()
                .preemptive()
                .basic("admin", "admin")
                .get("http://localhost:4111/api/v1/admin/users")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .body("username", Matchers.hasItem("kate100"));
    }

    public static Stream<Arguments> userInvalidData() {
        return Stream.of(
                // username field validation
                Arguments.of("   ", "Password33$", "USER", "username", "Username cannot be blank"),
                Arguments.of("ab", "Password33$", "USER", "username", "Username must be between 3 and 15 characters"),
                Arguments.of("abc$", "Password33$", "USER", "username", "Username must contain only letters, digits, dashes, underscores, and dots"),
                Arguments.of("abc%", "Password33$", "USER", "username", "Username must contain only letters, digits, dashes, underscores, and dots")
        );

    }

    @MethodSource("userInvalidData")
    @ParameterizedTest
    public void adminCanNotCreateUserWithInvalidData(String username, String password, String role, String errorKey, String errorValue) {
        String requestBody = String.format(
                """
                        {
                          "username": "%s",
                          "password": "%s",
                          "role": "%s"
                        }
                        """, username, password, role);
        List<Map<String, Object>> users = given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .auth()
                .preemptive()
                .basic("admin", "admin")
                .get("http://localhost:4111/api/v1/admin/users")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract()
                .path("$");

        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic YWRtaW46YWRtaW4=")
                .body(requestBody)
                .post("http://localhost:4111/api/v1/admin/users")
                .then()
                .assertThat()
                .statusCode(HttpStatus.SC_BAD_REQUEST)
                .body(errorKey, Matchers.contains(errorValue));

        List<Map<String, Object>> usersAfterCreateNewUser = given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .auth()
                .preemptive()
                .basic("admin", "admin")
                .get("http://localhost:4111/api/v1/admin/users")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract()
                .path("$");

        assertEquals(users.size(), usersAfterCreateNewUser.size());

    }
}