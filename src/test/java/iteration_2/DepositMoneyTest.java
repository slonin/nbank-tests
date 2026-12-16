package iteration_2;

import io.restassured.http.ContentType;
import org.apache.hc.core5.http.HttpStatus;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertNull;

public class DepositMoneyTest {
    @ParameterizedTest
    @ValueSource(doubles = {5000, 0.01})
    public void userCanDepositValidAmountTest(double value) {

        float currentMoney = given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .get("http://localhost:4111/api/v1/customer/accounts")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract()
                .path("find { it.id == 1 }.balance");


        float updatedMoney = given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .body("""
                               {  "id": 1,
                                     "balance": %s
                               }
                        """.formatted(value))
                .post("http://localhost:4111/api/v1/accounts/deposit")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract()
                .path("balance");

        /*
            При большом кол-ве переводов погрешность придется менять
            (gpt при работе с денежными значениями рекомендует BigDecimal)
        */
        assertEquals(currentMoney + value, updatedMoney, 0.001);
    }

    public static Stream<Arguments> depositInvalidData() {
        return Stream.of(
                Arguments.of(0, "Deposit amount must be at least 0.01"),
                Arguments.of(-0.01, "Deposit amount must be at least 0.01"),
                Arguments.of(5000.01, "Deposit amount cannot exceed 5000")
        );
    }

    @ParameterizedTest
    @MethodSource("depositInvalidData")
    public void userCannotDepositInvalidAmountTest(double value, String errorText) {
        float currentMoney = given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .get("http://localhost:4111/api/v1/customer/accounts")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract()
                .path("find { it.id == 1 }.balance");

        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .body("""
                                                {  "id": 1,
                                                      "balance": %s
                                                }
                        """.formatted(value))
                .post("http://localhost:4111/api/v1/accounts/deposit")
                .then()
                .statusCode(HttpStatus.SC_BAD_REQUEST)
                .body(Matchers.equalTo(errorText));

        float currentMoneyAfterDeposit = given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .get("http://localhost:4111/api/v1/customer/accounts")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract()
                .path("find { it.id == 1 }.balance");


        assertEquals(currentMoney, currentMoneyAfterDeposit);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "money"})
    public void userCannotDepositNonNumericValueTest(String value) {
        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .body("""
                                                {  "id": 1,
                                                      "balance": "%s"
                                                }
                        """.formatted(value))
                .post("http://localhost:4111/api/v1/accounts/deposit")
                .then()
                .statusCode(HttpStatus.SC_INTERNAL_SERVER_ERROR);
    }

    @Test
    public void userCannotDepositToNonExistingAccount() {
        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .body("""
                                                {  "id": 1000,
                                                      "balance": 1000
                                                }
                        """)
                .post("http://localhost:4111/api/v1/accounts/deposit")
                .then()
                .statusCode(HttpStatus.SC_FORBIDDEN)
                .body(Matchers.equalTo("Unauthorized access to account"));

        var nonExistingAccount = given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .get("http://localhost:4111/api/v1/customer/accounts")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract().path("find {it.id == 1000}");

        //  Проверяем, что счёт с указанным ID не был создан
        assertNull(nonExistingAccount);
    }

    @Test
    public void userCannotDepositToAnotherUsersAccount() {
        float anotherUserBalanceBeforeDeposit = given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .auth()
                .preemptive()
                .basic("admin", "admin")
                .get("http://localhost:4111/api/v1/admin/users")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract().path("find {it.id == 10}.accounts[0].balance");

        given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .header("Authorization", "Basic ZGFuaWlsMTk5MzpEYW5paWwxOTkzQA==")
                .body("""
                                                {  "id": 9,
                                                      "balance": 1000
                                                }
                        """)
                .post("http://localhost:4111/api/v1/accounts/deposit")
                .then()
                .statusCode(HttpStatus.SC_FORBIDDEN)
                .body(Matchers.equalTo("Unauthorized access to account"));

        float anotherUserBalanceAfterDeposit = given()
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .auth()
                .preemptive()
                .basic("admin", "admin")
                .get("http://localhost:4111/api/v1/admin/users")
                .then()
                .statusCode(HttpStatus.SC_OK)
                .extract().path("find {it.id == 10}.accounts[0].balance");

        assertEquals(anotherUserBalanceBeforeDeposit, anotherUserBalanceAfterDeposit);
    }
}
