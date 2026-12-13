package hr.tvz.salon.booking;

import hr.tvz.salon.booking.dto.BookingRequest;
import hr.tvz.salon.booking.dto.BookingResponse;
import hr.tvz.salon.booking.dto.SlotResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Javni REST API rezervacija: aktivne usluge, frizeri (po želji samo oni koji rade odabranu uslugu),
 * slobodni termini za dan i nova rezervacija. Kontroler samo provjerava ulaz (Bean Validation,
 * {@code @Valid} i {@code @Positive}) i prosljeđuje poziv {@link BookingService}-u, koji radi s bazom.
 * Iznimke pretvara u JSON odgovor {@link ApiErrorHandler}. Sve rute su javne (vidi {@code SecurityConfig}).
 */
@RestController
@Validated
@RequestMapping("/api")
@CrossOrigin(origins = "${salon.frontend-origin:http://localhost:5173}")
public class BookingController {
    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GetMapping("/services")
    public List<BookingService.ServiceDto> services() {
        return bookingService.services();
    }

    @GetMapping("/employees")
    public List<BookingService.EmployeeDto> employees(@RequestParam(required = false) @Positive Long serviceId) {
        return bookingService.employees(serviceId);
    }

    @GetMapping("/availability")
    public List<SlotResponse> availability(@RequestParam @Positive long employeeId,
                                            @RequestParam @Positive long serviceId,
                                            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return bookingService.availableSlots(employeeId, serviceId, date);
    }

    @PostMapping("/bookings")
    public ResponseEntity<BookingResponse> book(@Valid @RequestBody BookingRequest request) {
        BookingResponse response = bookingService.book(request);
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED).body(response);
    }
}
