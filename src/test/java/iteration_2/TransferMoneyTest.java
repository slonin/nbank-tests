package iteration_2;

import io.restassured.RestAssured;
import io.restassured.filter.log.RequestLoggingFilter;
import io.restassured.filter.log.ResponseLoggingFilter;
import io.restassured.http.ContentType;
import org.apache.hc.core5.http.HttpStatus;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class TransferMoneyTest {
    @BeforeAll
    public static void setupRestAssured() {
        RestAssured.filters(
                List.of(new RequestLoggingFilter(),
                        new ResponseLoggingFilter()));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.01, 10000})
    public void userCanTransferValidAmountTest(double value) {
        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .body("""
                                {
                                  "senderAccountId": 1,
                                  "receiverAccountId": 3,
                                  "amount": %s
                                }
                        """.formatted(value))
                .post("http://localhost:4111/api/v1/accounts/transfer")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .body("message", Matchers.equalTo("Transfer successful"));
    }

    @Test
    public void userCanTransferValidAmountToAnotherUserTest() {

        int anotherAccountId = given().
                contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .auth()
                .preemptive()
                .basic("admin", "admin")
                .when()
                .get("http://localhost:4111/api/v1/admin/users")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract()
                .path("find { it.id != 1 && it.accounts }.accounts[0].id");

        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .body("""
                                {
                                  "senderAccountId": 1,
                                  "receiverAccountId": %d,
                                  "amount": 1000
                                }
                        """.formatted(anotherAccountId))
                .post("http://localhost:4111/api/v1/accounts/transfer")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .body("message", Matchers.equalTo("Transfer successful"));
    }

    public static Stream<Arguments> transferInvalidData() {
        return Stream.of(
                Arguments.of(0, "Transfer amount must be at least 0.01"),
                Arguments.of(-0.01, "Transfer amount must be at least 0.01"),
                Arguments.of(10000.01, "Transfer amount cannot exceed 10000")
        );
    }

    @ParameterizedTest
    @MethodSource("transferInvalidData")
    public void userCannotTransferInvalidAmountTest(double value, String errorText) {
        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .body("""
                                {
                                  "senderAccountId": 1,
                                  "receiverAccountId": 3,
                                  "amount": %s
                                }
                        """.formatted(value))
                .post("http://localhost:4111/api/v1/accounts/transfer")
                .then()
                .statusCode(HttpStatus.SC_BAD_REQUEST)
                .body(Matchers.equalTo(errorText));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "money"})
    public void userCannotTransferNonNumericAmountTest(String value) {
        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .body("""
                                {
                                  "senderAccountId": 1,
                                  "receiverAccountId": 3,
                                  "amount": "%s"
                                }
                        """.formatted(value))
                .post("http://localhost:4111/api/v1/accounts/transfer")
                .then()
                .statusCode(HttpStatus.SC_INTERNAL_SERVER_ERROR);
    }

    @Test
    public void userCannotTransferMoreThanHeHasTest() {
        Map<String, Object> account = given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .get("http://localhost:4111/api/v1/customer/accounts")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract()
                .path("find { it.id != 1 && it.balance < 10000 }");

        assertNotNull(account, "Нет счёта отправителя с балансом меньше 10000, отличного от счёта №1");

        int accountId = (int) account.get("id");
        double balance = ((Number) account.get("balance")).doubleValue();
        double unavailableAmount = balance + 0.01;

        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .body("""
                               {
                                 "senderAccountId": %d,
                                 "receiverAccountId": 1,
                                 "amount": %s
                               }
                        """.formatted(accountId, unavailableAmount))
                .post("http://localhost:4111/api/v1/accounts/transfer")
                .then()
                .statusCode(HttpStatus.SC_BAD_REQUEST)
                .body(Matchers.equalTo("Invalid transfer: insufficient funds or invalid accounts"));
    }
}
