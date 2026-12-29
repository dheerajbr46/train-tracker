package com.traintracker.api;

import com.traintracker.push.PushService;
import com.traintracker.push.PushSubscription;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Turns alerts on this browser's lock screen on and off. */
@RestController
@RequestMapping("/api/push")
public class PushController {

    private final PushService push;

    public PushController(PushService push) {
        this.push = push;
    }

    public record Key(String publicKey) {
    }

    @GetMapping("/key")
    public Key key() {
        return new Key(push.publicKey());
    }

    @PutMapping("/subscription")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void subscribe(@RequestHeader(TripController.KEY_HEADER) String key, @RequestBody PushSubscription subscription) {
        push.subscribe(TravellerKey.hash(key), subscription);
    }

    public record Endpoint(String endpoint) {
    }

    /** Knowing the address is proof enough, since only the browser itself and the push service do. */
    @DeleteMapping("/subscription")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(@RequestBody Endpoint subscription) {
        push.unsubscribe(subscription.endpoint());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalid(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "This browser's alerts can't be used");
    }
}
