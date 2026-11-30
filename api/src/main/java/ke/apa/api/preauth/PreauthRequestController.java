package ke.apa.api.preauth;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import ke.apa.api.preauth.PreauthRequestDtos.DeclinePreauthRequest;
import ke.apa.api.preauth.PreauthRequestDtos.PreauthRequestResponse;
import ke.apa.api.preauth.PreauthRequestDtos.SubmitPreauthRequest;
import ke.apa.api.preauth.PreauthRequestDtos.SubmitResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(PreauthRequestController.BASE_PATH)
public class PreauthRequestController {

    static final String BASE_PATH = "/api/preauth-requests";

    private final PreauthRequestService service;

    public PreauthRequestController(PreauthRequestService service) {
        this.service = service;
    }

    /** Returns 201 for a new request, or 200 with the stored request when this hospital already sent the reference. */
    @PostMapping
    @ApiResponse(responseCode = "201", description = "Created a new request")
    @ApiResponse(responseCode = "200", description = "This hospital already sent the reference; the stored request")
    public ResponseEntity<PreauthRequestResponse> submit(@Valid @RequestBody SubmitPreauthRequest request) {
        SubmitResult result = service.submit(request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .location(URI.create(BASE_PATH + "/" + result.request().id()))
                .body(result.request());
    }

    @GetMapping
    public List<PreauthRequestResponse> list(@RequestParam(required = false) PreauthStatus status) {
        return service.list(status);
    }

    @GetMapping("/{id}")
    public PreauthRequestResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping("/{id}/approve")
    public PreauthRequestResponse approve(@PathVariable long id) {
        return service.approve(id);
    }

    @PostMapping("/{id}/decline")
    public PreauthRequestResponse decline(@PathVariable long id, @Valid @RequestBody DeclinePreauthRequest request) {
        return service.decline(id, request);
    }
}
