package hr.tvz.salon.admin;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Read endpoints for the admin editor. Public catalog endpoints intentionally
 * expose only active records; the admin editor must see inactive records too.
 *
 * <p>Popisi za administraciju (samo ADMIN): sve usluge i frizeri uključujući neaktivne, dodjele usluga
 * frizerima i tjedno radno vrijeme. Izmjene istih podataka radi {@link AdminController}.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminCatalogController {
    private final JdbcTemplate jdbc;

    public AdminCatalogController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/services")
    public List<ServiceRow> services() {
        return jdbc.query(
            "SELECT id, name, description, duration_minutes, price_eur, active " +
            "FROM services ORDER BY id",
            (rs, i) -> new ServiceRow(rs.getLong("id"), rs.getString("name"),
                rs.getString("description"), rs.getInt("duration_minutes"),
                rs.getBigDecimal("price_eur"), rs.getBoolean("active"))
        );
    }

    @GetMapping("/employees")
    public List<EmployeeRow> employees() {
        return jdbc.query(
            "SELECT id, display_name, active FROM employees ORDER BY id",
            (rs, i) -> new EmployeeRow(rs.getLong("id"), rs.getString("display_name"),
                rs.getBoolean("active"))
        );
    }

    @GetMapping("/employee-services")
    public List<EmployeeServiceRow> employeeServices() {
        return jdbc.query(
            "SELECT employee_id, service_id FROM employee_services ORDER BY employee_id, service_id",
            (rs, i) -> new EmployeeServiceRow(rs.getLong("employee_id"), rs.getLong("service_id"))
        );
    }

    @GetMapping("/working-hours")
    public List<WorkingHoursRow> workingHours() {
        return jdbc.query(
            "SELECT employee_id, iso_day, start_time, end_time " +
            "FROM working_hours ORDER BY employee_id, iso_day",
            (rs, i) -> new WorkingHoursRow(rs.getLong("employee_id"), rs.getInt("iso_day"),
                rs.getTime("start_time").toLocalTime(),
                rs.getTime("end_time").toLocalTime())
        );
    }

    // JSON oblici redaka koje administracija prikazuje.
    public record ServiceRow(Long id, String name, String description, int durationMinutes,
                             BigDecimal priceEur, boolean active) {}
    public record EmployeeRow(Long id, String displayName, boolean active) {}
    public record EmployeeServiceRow(Long employeeId, Long serviceId) {}
    public record WorkingHoursRow(Long employeeId, int isoDay,
                                  LocalTime startTime, LocalTime endTime) {}
}
