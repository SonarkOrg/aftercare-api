package com.aftercare.aftercareapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import com.aftercare.aftercareapi.support.IntegrationTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PatientControllerTests extends IntegrationTest {

	private ObjectMapper objectMapper;

	@org.junit.jupiter.api.BeforeEach
	void init() {
		objectMapper = om;
		// these tests exercise gender and address, which a clinic collects only when it switches them on (PRIV-A-17)
		jdbc.update("update clinic_settings set collect_gender = true, collect_address = true where id = 1");
	}

	private static String patientJson(String firstName, String email) {
		return """
				{
				  "id": 9999,
				  "firstName": "%s",
				  "lastName": "Tremblay",
				  "email": "%s",
				  "phone": "514-555-0100",
				  "gender": "female",
				  "password": "should-be-ignored",
				  "address": {"city": "Montreal", "state": "QC", "zip": "H2X 1Y4"}
				}
				""".formatted(firstName, email);
	}

	private long createPatient() throws Exception {
		String body = mockMvc.perform(post("/api/patients/register")
						.with(staffAs(SUB_ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(patientJson("Alice", "alice@example.com")))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		JsonNode node = objectMapper.readTree(body);
		return node.get("id").asLong();
	}

	@Test
	void unauthenticatedListIsRejected() throws Exception {
		mockMvc.perform(get("/api/patients"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void createReturnsDtoWithIdAndNoPassword() throws Exception {
		mockMvc.perform(post("/api/patients/register")
						.with(staffAs(SUB_ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(patientJson("Alice", "alice@example.com")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.id").value(org.hamcrest.Matchers.not(9999)))
				.andExpect(jsonPath("$.firstName").value("Alice"))
				.andExpect(jsonPath("$.password").doesNotExist());
	}

	@Test
	void getByIdReturnsPatient() throws Exception {
		long id = createPatient();
		mockMvc.perform(get("/api/patients/" + id).with(staffAs(SUB_ADMIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.address.city").value("Montreal"))
				.andExpect(jsonPath("$.password").doesNotExist());
	}

	@Test
	void patientJsonCarriesTheOutputOnlyContactConsentAndPutNeverChangesIt() throws Exception {
		long id = createPatient();
		mockMvc.perform(get("/api/patients/" + id).with(staffAs(SUB_ADMIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contactConsent").value("UNKNOWN"));
		mockMvc.perform(put("/api/patients/" + id + "/contact-consent").with(staffAs(SUB_ADMIN))
						.contentType(MediaType.APPLICATION_JSON).content("{\"contactConsent\":\"GRANTED\"}"))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/patients/" + id).with(staffAs(SUB_ADMIN)))
				.andExpect(jsonPath("$.contactConsent").value("GRANTED"));
		// a PUT that carries another value (and one that omits it) leaves the stored consent alone
		String withWithdrawn = patientJson("Alice", "alice@example.com").replace("\"password\"", "\"contactConsent\": \"WITHDRAWN\", \"password\"");
		mockMvc.perform(put("/api/patients/" + id).with(staffAs(SUB_ADMIN)).contentType(MediaType.APPLICATION_JSON).content(withWithdrawn))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contactConsent").value("GRANTED"));
		mockMvc.perform(put("/api/patients/" + id).with(staffAs(SUB_ADMIN)).contentType(MediaType.APPLICATION_JSON)
						.content(patientJson("Alice", "alice@example.com")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contactConsent").value("GRANTED"));
		JsonNode list = objectMapper.readTree(mockMvc.perform(get("/api/patients?ids=" + id).with(staffAs(SUB_ADMIN)))
				.andReturn().getResponse().getContentAsString()).get("items");
		org.junit.jupiter.api.Assertions.assertEquals(1, list.size());
		for (JsonNode n : list) {
			if (n.get("id").asLong() == id) {
				org.junit.jupiter.api.Assertions.assertEquals("GRANTED", n.get("contactConsent").asText());
			}
		}
		// a client-supplied consent on registration does not stick either
		String created = mockMvc.perform(post("/api/patients/register").with(staffAs(SUB_ADMIN)).contentType(MediaType.APPLICATION_JSON)
						.content(withWithdrawn))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.contactConsent").value("UNKNOWN"))
				.andReturn().getResponse().getContentAsString();
		org.junit.jupiter.api.Assertions.assertNotNull(created);
	}

	@Test
	void listReturnsOk() throws Exception {
		createPatient();
		mockMvc.perform(get("/api/patients").with(staffAs(SUB_ADMIN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items").isArray()).andExpect(jsonPath("$.hasMore").isBoolean());
	}

	@Test
	void getMissingReturnsNotFound() throws Exception {
		mockMvc.perform(get("/api/patients/123456789").with(staffAs(SUB_ADMIN)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("NOT_FOUND"))
				.andExpect(jsonPath("$.message").value("Patient not found"))
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.fieldErrors").isMap());
	}

	@Test
	void summaryHasFollowUpAndAlertCount() throws Exception {
		long plain = createPatient();
		long withFollowUp = createPatient();
		JsonNode f = newFollowUp(withFollowUp, "VISCERAL_SURGERY", "2026-10-13", null);
		mockMvc.perform(post("/api/public/q/" + f.get("accessCode").asText()).contentType(MediaType.APPLICATION_JSON)
				.content(checkInBody(8, null, false))).andExpect(status().isCreated());
		JsonNode list = objectMapper.readTree(mockMvc.perform(get("/api/patients?ids=" + plain + "," + withFollowUp).with(staffAs(SUB_ADMIN)))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("items");
		JsonNode a = null;
		JsonNode b = null;
		long prev = 0;
		for (JsonNode n : list) {
			org.junit.jupiter.api.Assertions.assertTrue(n.get("id").asLong() > prev);
			prev = n.get("id").asLong();
			if (n.get("id").asLong() == plain) a = n;
			if (n.get("id").asLong() == withFollowUp) b = n;
		}
		org.junit.jupiter.api.Assertions.assertTrue(a.get("activeFollowUp").isNull());
		org.junit.jupiter.api.Assertions.assertEquals(0, a.get("unresolvedAlertCount").asInt());
		org.junit.jupiter.api.Assertions.assertEquals("ACTIVE", b.get("activeFollowUp").get("status").asText());
		org.junit.jupiter.api.Assertions.assertEquals(1, b.get("unresolvedAlertCount").asInt());
		org.junit.jupiter.api.Assertions.assertEquals("Alice", b.get("firstName").asText());
	}

	@Test
	void deleteWithFollowUpOrAppointmentConflicts() throws Exception {
		long p1 = createPatient();
		newFollowUp(p1, "VISCERAL_SURGERY", "2026-10-13", null);
		mockMvc.perform(delete("/api/patients/" + p1).with(staffAs(SUB_ADMIN)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("PATIENT_HAS_RECORDS"));
		long p2 = createPatient();
		newAppointment(p2, "GENERAL_CONSULT", "VISCERAL_SURGERY", "2026-10-16T08:00:00");
		mockMvc.perform(delete("/api/patients/" + p2).with(staffAs(SUB_ADMIN)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("PATIENT_HAS_RECORDS"));
	}

	@Test
	void deleteWithOnlyANoteConflicts() throws Exception {
		long id = createPatient();
		mockMvc.perform(post("/api/patients/" + id + "/notes").with(staffAs(SUB_ADMIN)).contentType(MediaType.APPLICATION_JSON)
						.content("{\"body\":\"hello\"}"))
				.andExpect(status().isCreated());
		mockMvc.perform(delete("/api/patients/" + id).with(staffAs(SUB_ADMIN)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("PATIENT_HAS_RECORDS"));
	}

	@Test
	void deleteThenGetReturnsNotFound() throws Exception {
		long id = createPatient();
		mockMvc.perform(delete("/api/patients/" + id).with(staffAs(SUB_ADMIN)))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/api/patients/" + id).with(staffAs(SUB_ADMIN)))
				.andExpect(status().isNotFound());
	}

	@Test
	void deleteMissingReturnsNotFound() throws Exception {
		mockMvc.perform(delete("/api/patients/123456789").with(staffAs(SUB_ADMIN)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("NOT_FOUND"));
	}

	@Test
	void blankFirstNameReturnsBadRequest() throws Exception {
		mockMvc.perform(post("/api/patients/register")
						.with(staffAs(SUB_ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(patientJson("", "alice@example.com")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors.firstName").exists());
	}

	@Test
	void invalidEmailReturnsBadRequest() throws Exception {
		mockMvc.perform(post("/api/patients/register")
						.with(staffAs(SUB_ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(patientJson("Alice", "not-an-email")))
				.andExpect(status().isBadRequest());
	}

	@Test
	void overlongFirstNameReturnsBadRequest() throws Exception {
		mockMvc.perform(post("/api/patients/register")
						.with(staffAs(SUB_ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(patientJson("a".repeat(300), "alice@example.com")))
				.andExpect(status().isBadRequest());
	}

	@Test
	void missingAddressIsAccepted() throws Exception {
		String body = """
				{"firstName": "Zzz-Test Alice", "lastName": "Noaddress", "email": "alice@example.com",
				 "phone": "514-555-0100", "gender": "female"}
				""";
		mockMvc.perform(post("/api/patients/register")
						.with(staffAs(SUB_ADMIN))
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.address").doesNotExist());
	}

	@Test
	void onlyTheTwoNamesAreRequiredAndBlanksAreStoredAsNull() throws Exception {
		String body = """
				{"firstName": " Zzz-Test Minimal ", "lastName": "Names", "email": "", "phone": "  ", "gender": "",
				 "address": {"city": "", "state": " ", "zip": ""}}
				""";
		MvcResult r = mockMvc.perform(post("/api/patients/register").with(staffAs(SUB_ADMIN))
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andReturn();
		long id = json(r).get("id").asLong();
		java.util.Map<String, Object> row = jdbc.queryForMap("select first_name, email, phone, gender, city, state, zip, first_name_key, name_tokens, contact_consent from patients where id = ?", id);
		assertEquals("Zzz-Test Minimal", row.get("first_name"));
		for (String col : new String[]{"email", "phone", "gender", "city", "state", "zip"}) {
			assertNull(row.get(col), col);
		}
		assertEquals("ZZZTESTMINIMAL", row.get("first_name_key"));
		assertEquals(" NAMES ZZZ TEST MINIMAL ", row.get("name_tokens"));
		assertEquals("UNKNOWN", row.get("contact_consent"));
		// the file can be read, listed and updated with the optional members missing
		mockMvc.perform(get("/api/patients/" + id).with(staffAs(SUB_ADMIN))).andExpect(status().isOk());
		assertEquals(200, call(get("/api/patients")).getResponse().getStatus());
		assertEquals(200, call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/patients/" + id)
				.contentType(MediaType.APPLICATION_JSON).content("{\"firstName\":\"Zzz-Test Minimal\",\"lastName\":\"Renamed\"}")).getResponse().getStatus());
		assertEquals(1, auditCount(id, "PATIENT_CREATED"));
		assertEquals("source=form", jdbc.queryForObject("select detail from audit_events where patient_id = ? and action = 'PATIENT_CREATED'", String.class, id));
	}

	@Test
	void aNumberShapedNameIsRefusedOnRegisterAndUpdate() throws Exception {
		MvcResult r = mockMvc.perform(post("/api/patients/register").with(staffAs(SUB_ADMIN))
				.contentType(MediaType.APPLICATION_JSON).content("{\"firstName\":\"Zzz-Test\",\"lastName\":\"TREM 6854 1212\"}"))
				.andExpect(status().isBadRequest()).andReturn();
		assertEquals("looks like a health number", json(r).get("fieldErrors").get("lastName").asText());
		assertFalse(r.getResponse().getContentAsString().contains("6854"));
		long id = newPatient();
		MvcResult u = call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/patients/" + id)
				.contentType(MediaType.APPLICATION_JSON).content("{\"firstName\":\"TREM68541212\",\"lastName\":\"Patient\"}"));
		assertEquals(400, u.getResponse().getStatus());
		assertEquals("looks like a health number", json(u).get("fieldErrors").get("firstName").asText());
	}

	@Test
	void registerAnswersPossibleDuplicateOnTheFactsSentAndConfirmNewOverridesIt() throws Exception {
		String last = "Reg" + uniqueSuffix().replaceAll("[0-9]", "q");
		String body = "{\"firstName\":\"Zzz-Test Reg\",\"lastName\":\"" + last + "\",\"dateOfBirth\":\"1975-05-05\"}";
		assertEquals(201, mockMvc.perform(post("/api/patients/register").with(staffAs(SUB_ADMIN)).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus());
		MvcResult dup = mockMvc.perform(post("/api/patients/register").with(staffAs(SUB_ADMIN)).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
		assertEquals(409, dup.getResponse().getStatus());
		assertEquals("POSSIBLE_DUPLICATE", json(dup).get("error").asText());
		assertEquals(1, json(dup).get("details").get("candidates").size());
		// without a birth date or phone the rule has nothing to compare: no guard
		String bare = "{\"firstName\":\"Zzz-Test Reg\",\"lastName\":\"" + last + "\"}";
		assertEquals(201, mockMvc.perform(post("/api/patients/register").with(staffAs(SUB_ADMIN)).contentType(MediaType.APPLICATION_JSON).content(bare)).andReturn().getResponse().getStatus());
		MvcResult confirmed = mockMvc.perform(post("/api/patients/register").param("confirmNew", "true").with(staffAs(SUB_ADMIN))
				.contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
		assertEquals(201, confirmed.getResponse().getStatus());
		long id = json(confirmed).get("id").asLong();
		assertEquals(1, auditCount(id, "DUPLICATE_OVERRIDDEN"));
	}

	@Test
	void aPatientWithoutAnEmailYieldsNoRecipientForTheEmailChannel() throws Exception {
		long p = newPatientMinimal("Zzz-Test Noemail", "Recipient");
		JsonNode f = newFollowUp(p, "VISCERAL_SURGERY", "2026-10-13", null);
		long fu = f.get("followUp").get("id").asLong();
		settings(true, true);
		consent(p, "GRANTED", "EMAIL", null);
		MvcResult r = call(post("/api/follow-ups/" + fu + "/send-link").contentType(MediaType.APPLICATION_JSON).content("{\"channel\":\"EMAIL\"}"));
		assertEquals(409, r.getResponse().getStatus());
		assertEquals("NO_RECIPIENT", json(r).get("error").asText());
	}

	@Test
	void changingThePhoneOrEmailOrBirthDateStampsTheChangeTimes() throws Exception {
		long id = newPatient();
		assertNull(jdbc.queryForObject("select phone_changed_at from patients where id = ?", java.sql.Timestamp.class, id));
		String base = "{\"firstName\":\"Test\",\"lastName\":\"Patient\",\"email\":\"t@example.com\",\"phone\":\"%s\",\"dateOfBirth\":%s}";
		assertEquals(200, call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/patients/" + id)
				.contentType(MediaType.APPLICATION_JSON).content(base.formatted("514-555-0199", "null"))).getResponse().getStatus());
		assertNotNull(jdbc.queryForObject("select phone_changed_at from patients where id = ?", java.sql.Timestamp.class, id));
		assertNull(jdbc.queryForObject("select email_changed_at from patients where id = ?", java.sql.Timestamp.class, id));
		assertNull(jdbc.queryForObject("select dob_changed_at from patients where id = ?", java.sql.Timestamp.class, id));
		assertEquals("9910555415", jdbc.queryForObject("select phone_rev from patients where id = ?", String.class, id));
		assertEquals(200, call(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/patients/" + id)
				.contentType(MediaType.APPLICATION_JSON).content(base.formatted("514-555-0199", "\"1980-01-01\""))).getResponse().getStatus());
		assertNotNull(jdbc.queryForObject("select dob_changed_at from patients where id = ?", java.sql.Timestamp.class, id));
		assertNull(jdbc.queryForObject("select email_changed_at from patients where id = ?", java.sql.Timestamp.class, id));
	}

	@Test
	void deletingAPatientDeletesItsDuplicateFlags() throws Exception {
		long a = newPatient();
		long b = newPatient();
		jdbc.update("insert into patient_duplicate_flags (patient_id, other_patient_id, status, flagged_at, flagged_by_sub) values (?, ?, 'OPEN', now(), 'test')", Math.min(a, b), Math.max(a, b));
		assertEquals(204, call(delete("/api/patients/" + a)).getResponse().getStatus());
		assertEquals(0, jdbc.queryForObject("select count(*) from patient_duplicate_flags where patient_id = ? or other_patient_id = ?", Integer.class, a, a));
	}

	@Test
	void unauthenticatedPostIsRejected() throws Exception {
		mockMvc.perform(post("/api/patients/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(patientJson("Alice", "alice@example.com")))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void unauthenticatedDeleteIsRejected() throws Exception {
		mockMvc.perform(delete("/api/patients/1"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void unauthenticatedGetByIdIsRejected() throws Exception {
		mockMvc.perform(get("/api/patients/1"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void invalidBearerTokenIsRejected() throws Exception {
		when(jwtDecoder.decode(anyString())).thenThrow(new BadJwtException("bad token"));
		mockMvc.perform(get("/api/patients").header("Authorization", "Bearer garbage"))
				.andExpect(status().isUnauthorized());
	}

}
