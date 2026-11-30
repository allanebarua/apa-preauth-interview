package ke.apa.api.preauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/**
 * Covers every row of the contract's "Rules and boundary tests" table. The database is shared
 * across tests (and holds the seeded rows), so each test uses its own unique references.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PreauthRequestControllerTest {

    private static final String BASE = "/api/preauth-requests";
    private static final JsonMapper JSON = new JsonMapper();

    @Autowired
    private MockMvc mockMvc;

    // --- Submit

    @Test
    void submitCreatesPendingRequestWithLocation() throws Exception {
        String ref = uniqueRef();
        String body = """
                {
                  "hospitalPreauthReference": "%s",
                  "memberNumber": "APA-778812",
                  "hospitalName": "Kenyatta National Hospital",
                  "procedure": "Knee arthroscopy",
                  "estimatedCost": 185000.00
                }
                """.formatted(ref);

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.hospitalPreauthReference").value(ref))
                .andExpect(jsonPath("$.memberNumber").value("APA-778812"))
                .andExpect(jsonPath("$.hospitalName").value("Kenyatta National Hospital"))
                .andExpect(jsonPath("$.procedure").value("Knee arthroscopy"))
                .andExpect(jsonPath("$.estimatedCost").value(185000.00))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.declineReason").value(nullValue()))
                .andExpect(jsonPath("$.autoApproved").value(false))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.decidedAt").value(nullValue()))
                .andExpect(jsonPath("$.version").doesNotExist())
                .andExpect(result -> assertThat(result.getResponse().getHeader("Location"))
                        .isEqualTo(BASE + "/" + idOf(result.getResponse().getContentAsString())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"49999.99", "0.01"})
    void costStrictlyUnderThresholdIsAutoApproved(String cost) throws Exception {
        submit(uniqueRef(), cost)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.autoApproved").value(true))
                .andExpect(jsonPath("$.decidedAt").value(notNullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"50000.00", "50000.01"})
    void costAtOrAboveThresholdIsPending(String cost) throws Exception {
        submit(uniqueRef(), cost)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.autoApproved").value(false))
                .andExpect(jsonPath("$.decidedAt").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "100.123", "1000000000000.00"})
    void invalidCostIsRejected(String cost) throws Exception {
        submit(uniqueRef(), cost)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.estimatedCost").exists())
                .andExpect(jsonPath("$.requestId").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {"100.12", "999999999999.99"})
    void costAtPrecisionLimitsIsAccepted(String cost) throws Exception {
        submit(uniqueRef(), cost)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estimatedCost").value(Double.parseDouble(cost)));
    }

    @Test
    void missingCostIsRejected() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                        {
                          "hospitalPreauthReference": "%s",
                          "memberNumber": "APA-778812",
                          "hospitalName": "Kenyatta National Hospital",
                          "procedure": "Knee arthroscopy"
                        }
                        """.formatted(uniqueRef())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.estimatedCost").exists());
    }

    @Test
    void nonNumericCostIsMalformed() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                        {
                          "hospitalPreauthReference": "%s",
                          "memberNumber": "APA-778812",
                          "hospitalName": "Kenyatta National Hospital",
                          "procedure": "Knee arthroscopy",
                          "estimatedCost": "lots"
                        }
                        """.formatted(uniqueRef())))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.requestId").exists());
    }

    @Test
    void malformedJsonIsRejectedWithoutFieldErrors() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                        {"hospitalPreauthReference": "KNH-1",
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    static Stream<Arguments> blankStringFields() {
        List<String> fields = List.of("hospitalPreauthReference", "memberNumber", "hospitalName", "procedure");
        List<String> blanks = Arrays.asList(null, "", "   ");
        return fields.stream().flatMap(field -> blanks.stream().map(blank -> Arguments.of(field, blank)));
    }

    /** {@code null} stands for "field omitted". */
    @ParameterizedTest(name = "{0} = [{1}]")
    @MethodSource("blankStringFields")
    void requiredStringsMustNotBeBlank(String field, String value) throws Exception {
        Map<String, Object> body = validBody(uniqueRef());
        if (value == null) {
            body.remove(field);
        } else {
            body.put(field, value);
        }
        postBody(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors." + field).exists());
    }

    static Stream<Arguments> maxLengths() {
        return Stream.of(
                Arguments.of("hospitalPreauthReference", 50),
                Arguments.of("memberNumber", 30),
                Arguments.of("hospitalName", 120),
                Arguments.of("procedure", 200));
    }

    @ParameterizedTest(name = "{0} max {1}")
    @MethodSource("maxLengths")
    void stringsAcceptMaxLengthAndRejectOneMore(String field, int max) throws Exception {
        Map<String, Object> atMax = validBody(uniqueRef());
        atMax.put(field, ofLength(max));
        postBody(atMax)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$." + field).value(atMax.get(field)));

        Map<String, Object> overMax = validBody(uniqueRef());
        overMax.put(field, ofLength(max + 1));
        postBody(overMax)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors." + field).exists());
    }

    @Test
    void lengthIsMeasuredAfterTrimming() throws Exception {
        Map<String, Object> body = validBody(uniqueRef());
        body.put("memberNumber", "  " + "M".repeat(30) + "  ");
        postBody(body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.memberNumber").value("M".repeat(30)));
    }

    @Test
    void stringsAreTrimmedBeforeStoringAndUniquenessCheck() throws Exception {
        String ref = uniqueRef();
        Map<String, Object> first = validBody(" " + ref + " ");
        first.put("memberNumber", "  APA-778812 ");
        first.put("hospitalName", " Kenyatta National Hospital ");
        first.put("procedure", " Knee arthroscopy ");
        long id = idOf(postBody(first)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hospitalPreauthReference").value(ref))
                .andExpect(jsonPath("$.memberNumber").value("APA-778812"))
                .andExpect(jsonPath("$.hospitalName").value("Kenyatta National Hospital"))
                .andExpect(jsonPath("$.procedure").value("Knee arthroscopy"))
                .andReturn()
                .getResponse()
                .getContentAsString());

        submit(ref, "185000.00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void resubmittingSameReferenceReturnsExistingRequest() throws Exception {
        String ref = uniqueRef();
        long id = idOf(submit(ref, "185000.00")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());

        submit(ref, "185000.00")
                .andExpect(status().isOk())
                .andExpect(header().string("Location", BASE + "/" + id))
                .andExpect(jsonPath("$.id").value(id));

        mockMvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.hospitalPreauthReference == '" + ref + "')]", hasSize(1)));
    }

    @Test
    void resubmitWithDifferentDetailsLeavesStoredRequestUnchanged() throws Exception {
        String ref = uniqueRef();
        long id = idOf(submit(ref, "185000.00").andReturn().getResponse().getContentAsString());

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                        {
                          "hospitalPreauthReference": "%s",
                          "memberNumber": "APA-000001",
                          "hospitalName": "Kenyatta National Hospital",
                          "procedure": "Cataract surgery",
                          "estimatedCost": 1000.00
                        }
                        """.formatted(ref)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.estimatedCost").value(185000.00))
                .andExpect(jsonPath("$.memberNumber").value("APA-778812"))
                .andExpect(jsonPath("$.status").value("PENDING"));

        mockMvc.perform(get(BASE + "/" + id))
                .andExpect(jsonPath("$.estimatedCost").value(185000.00));
    }

    @Test
    void sameReferenceFromAnotherHospitalIsANewRequest() throws Exception {
        String ref = uniqueRef();
        long knh = idOf(submit(ref, "185000.00")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());

        Map<String, Object> other = validBody(ref);
        other.put("hospitalName", "The Nairobi Hospital");
        long nairobi = idOf(postBody(other)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hospitalName").value("The Nairobi Hospital"))
                .andReturn()
                .getResponse()
                .getContentAsString());

        assertThat(nairobi).isNotEqualTo(knh);
        postBody(other).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(nairobi));
        submit(ref, "185000.00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(knh));
    }

    @Test
    void resubmitOfDeclinedRequestReturnsItDeclined() throws Exception {
        String ref = uniqueRef();
        long id = idOf(submit(ref, "185000.00").andReturn().getResponse().getContentAsString());
        decline(id, """
                {"reason": "Not covered"}
                """).andExpect(status().isOk());

        submit(ref, "185000.00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("DECLINED"))
                .andExpect(jsonPath("$.declineReason").value("Not covered"));
    }

    @Test
    void referenceComparisonIsCaseSensitive() throws Exception {
        String ref = uniqueRef();
        long upper = idOf(submit(ref.toUpperCase(Locale.ROOT), "185000.00")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());
        submit(ref.toLowerCase(Locale.ROOT), "185000.00")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(not((int) upper)));
    }

    // --- List

    @Test
    void listReturnsAllNewestFirst() throws Exception {
        long older =
                idOf(submit(uniqueRef(), "185000.00").andReturn().getResponse().getContentAsString());
        long newer =
                idOf(submit(uniqueRef(), "100.00").andReturn().getResponse().getContentAsString());

        String body = mockMvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(2))))
                .andReturn()
                .getResponse()
                .getContentAsString();

        List<Integer> ids = JsonPath.read(body, "$[*].id");
        List<String> createdAts = JsonPath.read(body, "$[*].createdAt");
        assertThat(ids.indexOf((int) newer)).isLessThan(ids.indexOf((int) older));
        for (int i = 1; i < ids.size(); i++) {
            Instant previous = Instant.parse(createdAts.get(i - 1));
            Instant current = Instant.parse(createdAts.get(i));
            assertThat(previous).isAfterOrEqualTo(current);
            if (previous.equals(current)) {
                assertThat(ids.get(i - 1)).isGreaterThan(ids.get(i));
            }
        }
    }

    @Test
    void listFiltersByStatus() throws Exception {
        submit(uniqueRef(), "185000.00");
        submit(uniqueRef(), "100.00");

        mockMvc.perform(get(BASE).param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$[*].status", everyItem(is("PENDING"))));
        mockMvc.perform(get(BASE).param("status", "APPROVED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].status", everyItem(is("APPROVED"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"pending", "FOO"})
    void listRejectsUnknownStatus(String value) throws Exception {
        mockMvc.perform(get(BASE).param("status", value))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.requestId").exists());
    }

    // --- Get

    @Test
    void getReturnsRequest() throws Exception {
        String ref = uniqueRef();
        long id = idOf(submit(ref, "185000.00").andReturn().getResponse().getContentAsString());

        mockMvc.perform(get(BASE + "/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.hospitalPreauthReference").value(ref));
    }

    @Test
    void unknownIdIsNotFoundEverywhere() throws Exception {
        mockMvc.perform(get(BASE + "/999999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Pre-authorization request 999999 not found"))
                .andExpect(jsonPath("$.requestId").exists());
        mockMvc.perform(post(BASE + "/999999/approve"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Pre-authorization request 999999 not found"));
        decline(999999, """
                {"reason": "Not covered"}
                """)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Pre-authorization request 999999 not found"));
    }

    // --- Approve

    @Test
    void approvePendingRequest() throws Exception {
        long id =
                idOf(submit(uniqueRef(), "185000.00").andReturn().getResponse().getContentAsString());

        mockMvc.perform(post(BASE + "/" + id + "/approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.autoApproved").value(false))
                .andExpect(jsonPath("$.decidedAt").value(notNullValue()))
                .andExpect(jsonPath("$.declineReason").value(nullValue()));
    }

    @Test
    void approveAnApprovedRequestConflicts() throws Exception {
        long id =
                idOf(submit(uniqueRef(), "185000.00").andReturn().getResponse().getContentAsString());
        mockMvc.perform(post(BASE + "/" + id + "/approve")).andExpect(status().isOk());

        mockMvc.perform(post(BASE + "/" + id + "/approve"))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Request is already APPROVED and can't change"))
                .andExpect(jsonPath("$.requestId").exists());
    }

    @Test
    void approveAnAutoApprovedRequestConflicts() throws Exception {
        long id = idOf(submit(uniqueRef(), "100.00").andReturn().getResponse().getContentAsString());

        mockMvc.perform(post(BASE + "/" + id + "/approve"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Request is already APPROVED and can't change"));
    }

    @Test
    void approveADeclinedRequestConflicts() throws Exception {
        long id =
                idOf(submit(uniqueRef(), "185000.00").andReturn().getResponse().getContentAsString());
        decline(id, """
                {"reason": "Not covered"}
                """).andExpect(status().isOk());

        mockMvc.perform(post(BASE + "/" + id + "/approve"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Request is already DECLINED and can't change"));
    }

    // --- Decline

    @Test
    void declinePendingRequest() throws Exception {
        long id =
                idOf(submit(uniqueRef(), "185000.00").andReturn().getResponse().getContentAsString());

        decline(id, """
                {"reason": "  Not covered  "}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"))
                .andExpect(jsonPath("$.declineReason").value("Not covered"))
                .andExpect(jsonPath("$.decidedAt").value(notNullValue()))
                .andExpect(jsonPath("$.autoApproved").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"reason\": \"\"}", "{\"reason\": \"   \"}"})
    void declineNeedsAReason(String body) throws Exception {
        long id =
                idOf(submit(uniqueRef(), "185000.00").andReturn().getResponse().getContentAsString());

        decline(id, body)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.reason").exists());
        mockMvc.perform(get(BASE + "/" + id)).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void declineReasonAcceptsMaxLengthAndRejectsOneMore() throws Exception {
        long tooLong =
                idOf(submit(uniqueRef(), "185000.00").andReturn().getResponse().getContentAsString());
        decline(tooLong, """
                {"reason": "%s"}
                """.formatted("r".repeat(501)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());

        long atMax =
                idOf(submit(uniqueRef(), "185000.00").andReturn().getResponse().getContentAsString());
        decline(atMax, """
                {"reason": "%s"}
                """.formatted("r".repeat(500)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.declineReason").value("r".repeat(500)));
    }

    @Test
    void declineValidatesBodyBeforeExistence() throws Exception {
        decline(999999, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());
    }

    @Test
    void declineValidatesBodyBeforeState() throws Exception {
        long id = idOf(submit(uniqueRef(), "100.00").andReturn().getResponse().getContentAsString());
        decline(id, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").exists());
    }

    @Test
    void declineAnApprovedRequestConflicts() throws Exception {
        long id =
                idOf(submit(uniqueRef(), "185000.00").andReturn().getResponse().getContentAsString());
        mockMvc.perform(post(BASE + "/" + id + "/approve")).andExpect(status().isOk());

        decline(id, """
                {"reason": "Not covered"}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Request is already APPROVED and can't change"));
    }

    @Test
    void declineAnAutoApprovedRequestConflicts() throws Exception {
        long id = idOf(submit(uniqueRef(), "49999.99").andReturn().getResponse().getContentAsString());

        decline(id, """
                {"reason": "Not covered"}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Request is already APPROVED and can't change"));
    }

    @Test
    void declineADeclinedRequestConflicts() throws Exception {
        long id =
                idOf(submit(uniqueRef(), "185000.00").andReturn().getResponse().getContentAsString());
        decline(id, """
                {"reason": "Not covered"}
                """).andExpect(status().isOk());

        decline(id, """
                {"reason": "Still not covered"}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Request is already DECLINED and can't change"));
        mockMvc.perform(get(BASE + "/" + id))
                .andExpect(jsonPath("$.declineReason").value("Not covered"));
    }

    // --- Helpers

    private ResultActions submit(String reference, String cost) throws Exception {
        return mockMvc.perform(
                post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                {
                  "hospitalPreauthReference": "%s",
                  "memberNumber": "APA-778812",
                  "hospitalName": "Kenyatta National Hospital",
                  "procedure": "Knee arthroscopy",
                  "estimatedCost": %s
                }
                """.formatted(reference, cost)));
    }

    private ResultActions postBody(Map<String, Object> body) throws Exception {
        return mockMvc.perform(
                post(BASE).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body)));
    }

    private ResultActions decline(long id, String body) throws Exception {
        return mockMvc.perform(post(BASE + "/" + id + "/decline")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static Map<String, Object> validBody(String reference) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("hospitalPreauthReference", reference);
        body.put("memberNumber", "APA-778812");
        body.put("hospitalName", "Kenyatta National Hospital");
        body.put("procedure", "Knee arthroscopy");
        body.put("estimatedCost", new BigDecimal("185000.00"));
        return body;
    }

    private static String uniqueRef() {
        return "T-" + UUID.randomUUID();
    }

    /** Unique, so the 50-char reference case doesn't collide across runs of the same test. */
    private static String ofLength(int length) {
        String unique = UUID.randomUUID().toString().replace("-", "");
        return (unique + "x".repeat(length)).substring(0, length);
    }

    private static long idOf(String responseBody) {
        return ((Number) JsonPath.read(responseBody, "$.id")).longValue();
    }
}
