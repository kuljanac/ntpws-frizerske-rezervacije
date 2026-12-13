package hr.tvz.salon.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AccountIntegrationTest {
    private static final String PASSWORD = "lozinka-za-test-123";
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder passwords;

    @Test
    void loginUsesSessionRenewsItsIdAndRequiresCsrf() throws Exception {
        String email = account("CUSTOMER");
        mvc.perform(json(post("/api/auth/login"), Map.of("email", email, "password", PASSWORD)))
            .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/auth/login").with(csrf()), Map.of("email", email, "password", "pogresna-lozinka")))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.message").value("Pogrešan e-mail ili lozinka."));
        mvc.perform(json(post("/api/auth/login").with(csrf()), Map.of("email", "nema-" + email, "password", PASSWORD)))
            .andExpect(status().isUnauthorized());

        var session = new MockHttpSession();
        String anonymousId = session.getId();
        mvc.perform(json(post("/api/auth/login").with(csrf()).session(session),
                Map.of("email", email.toUpperCase(java.util.Locale.ROOT), "password", PASSWORD)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email))
            .andExpect(jsonPath("$.role").value("CUSTOMER"));
        assertNotEquals(anonymousId, session.getId());

        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
        mvc.perform(json(put("/api/auth/me").session(session), Map.of("displayName", "Klijentica")))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.message").value("Sigurnosni token nije valjan. Osvježite stranicu i pokušajte ponovno."));
        mvc.perform(json(put("/api/auth/me").session(session).with(csrf()), Map.of("displayName", "Klijentica")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Klijentica"));
        mvc.perform(get("/api/admin/users").session(session)).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.message").value("Nemate ovlasti za ovu radnju."));

        mvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.message").value("Prijavite se za nastavak."));
    }

    @Test
    void deactivationEndsOpenSessionsAndBlocksLogin() throws Exception {
        String email = account("EDITOR");
        long id = id(email);
        var session = login(email, PASSWORD);
        mvc.perform(get("/api/cms/articles").session(session)).andExpect(status().isOk());

        var admin = httpBasic(account("ADMIN"), PASSWORD);
        mvc.perform(json(put("/api/admin/users/" + id + "/active").with(admin), Map.of("active", false)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/cms/articles").session(session)).andExpect(status().isUnauthorized());
        mvc.perform(json(post("/api/auth/login").with(csrf()), Map.of("email", email, "password", PASSWORD)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.message").value("Račun je deaktiviran. Obratite se administratoru."));
        mvc.perform(get("/api/auth/me").with(httpBasic(email, PASSWORD))).andExpect(status().isUnauthorized());

        mvc.perform(json(put("/api/admin/users/" + id + "/active").with(admin), Map.of("active", true)))
            .andExpect(status().isOk());
        mvc.perform(get("/api/cms/articles").session(login(email, PASSWORD))).andExpect(status().isOk());
    }

    @Test
    void passwordChangeKeepsCurrentSessionAndSignsOutOthers() throws Exception {
        String email = account("CUSTOMER");
        var current = login(email, PASSWORD);
        var other = login(email, PASSWORD);
        String newPassword = "nova-lozinka-za-test-456";

        mvc.perform(json(put("/api/auth/password").session(current).with(csrf()),
                Map.of("currentPassword", "kriva-lozinka-1234", "newPassword", newPassword)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("Trenutna lozinka nije ispravna."));
        mvc.perform(json(put("/api/auth/password").session(current).with(csrf()),
                Map.of("currentPassword", PASSWORD, "newPassword", "kratka")))
            .andExpect(status().isBadRequest());
        mvc.perform(json(put("/api/auth/password").session(current).with(csrf()),
                Map.of("currentPassword", PASSWORD, "newPassword", "ž".repeat(37))))
            .andExpect(status().isBadRequest());

        mvc.perform(json(put("/api/auth/password").session(current).with(csrf()),
                Map.of("currentPassword", PASSWORD, "newPassword", newPassword)))
            .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").session(current)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(other)).andExpect(status().isUnauthorized());
        mvc.perform(json(post("/api/auth/login").with(csrf()), Map.of("email", email, "password", PASSWORD)))
            .andExpect(status().isUnauthorized());
        login(email, newPassword);
    }

    @Test
    void administratorManagesRolesButNobodyChangesTheirOwnAccount() throws Exception {
        String adminEmail = account("ADMIN");
        var admin = httpBasic(adminEmail, PASSWORD);
        String customerEmail = account("CUSTOMER");
        long customer = id(customerEmail);
        var customerSession = login(customerEmail, PASSWORD);

        mvc.perform(json(put("/api/admin/users/" + customer + "/role").session(customerSession).with(csrf()),
            Map.of("role", "ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").with(admin).param("q", customerEmail.toUpperCase(java.util.Locale.ROOT)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[*].email", hasItem(customerEmail)));
        mvc.perform(get("/api/admin/users").with(admin).param("role", "SUPERUSER")).andExpect(status().isBadRequest());

        mvc.perform(json(put("/api/admin/users/" + customer + "/role").with(admin), Map.of("role", "SUPERUSER")))
            .andExpect(status().isBadRequest());
        mvc.perform(json(put("/api/admin/users/999999999/role").with(admin), Map.of("role", "EDITOR")))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Korisnik nije pronađen"));
        mvc.perform(get("/api/cms/articles").session(customerSession)).andExpect(status().isForbidden());
        mvc.perform(json(put("/api/admin/users/" + customer + "/role").with(admin), Map.of("role", "EDITOR")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("EDITOR"));
        // The new role applies to the session that is already open.
        mvc.perform(get("/api/cms/articles").session(customerSession)).andExpect(status().isOk());

        long adminId = id(adminEmail);
        mvc.perform(json(put("/api/admin/users/" + adminId + "/role").with(admin), Map.of("role", "CUSTOMER")))
            .andExpect(status().isForbidden());
        mvc.perform(json(put("/api/admin/users/" + adminId + "/active").with(admin), Map.of("active", false)))
            .andExpect(status().isForbidden());
        assertEquals("ADMIN", jdbc.queryForObject("SELECT role FROM app_users WHERE id = ?", String.class, adminId));
    }

    @Test
    void registrationAssignsCustomerAndRejectsDuplicates() throws Exception {
        String email = "novi-" + UUID.randomUUID() + "@example.test";
        mvc.perform(json(post("/api/auth/register"), Map.of("email", email, "password", PASSWORD, "role", "ADMIN")))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("CUSTOMER"));
        mvc.perform(json(post("/api/auth/register"), Map.of("email", email.toUpperCase(java.util.Locale.ROOT),
            "password", PASSWORD))).andExpect(status().isConflict());
        mvc.perform(json(post("/api/auth/register"), Map.of("email", "nije-email", "password", PASSWORD)))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Neispravan zahtjev"));
        mvc.perform(json(post("/api/auth/register"), Map.of("email", "x" + email, "password", "kratka")))
            .andExpect(status().isBadRequest());
    }

    private MockHttpSession login(String email, String password) throws Exception {
        var session = new MockHttpSession();
        mvc.perform(json(post("/api/auth/login").with(csrf()).session(session), Map.of("email", email, "password", password)))
            .andExpect(status().isOk());
        return session;
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private String account(String role) {
        String email = role.toLowerCase(java.util.Locale.ROOT) + "-" + UUID.randomUUID() + "@example.test";
        jdbc.update("INSERT INTO app_users (email, password_hash, role) VALUES (?, ?, ?)",
            email, passwords.encode(PASSWORD), role);
        return email;
    }

    private long id(String email) {
        return jdbc.queryForObject("SELECT id FROM app_users WHERE email = ?", Long.class, email);
    }
}
