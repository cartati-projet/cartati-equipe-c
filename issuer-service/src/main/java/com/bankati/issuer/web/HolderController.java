package com.bankati.issuer.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.dto.HolderRequest;
import com.bankati.issuer.dto.HolderResponse;
import com.bankati.issuer.security.JwtVerifier;
import com.bankati.issuer.service.HolderService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/issuer/holders")
@Tag(name = "Porteurs")
@SecurityRequirement(name = "bearerAuth")
public class HolderController {

    private final HolderService holders;
    private final JwtVerifier jwt;

    public HolderController(HolderService holders, JwtVerifier jwt) {
        this.holders = holders;
        this.jwt = jwt;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HolderResponse create(@RequestHeader(value = "Authorization", required = false) String authorization,
                                 @Valid @RequestBody HolderRequest request) {
        return holders.create(jwt.authenticate(authorization), request);
    }

    /** Pour le personnel : tous les porteurs (500 au plus, par nom), ou celui d'un utilisateur précis avec ?userId=. */
    @GetMapping
    public List<HolderResponse> list(@RequestHeader(value = "Authorization", required = false) String authorization,
                                     @RequestParam(required = false) UUID userId) {
        return holders.search(jwt.authenticate(authorization), userId);
    }

    /** Le porteur retrouve son propre profil (utile à l'application du porteur). */
    @GetMapping("/me")
    public HolderResponse me(@RequestHeader(value = "Authorization", required = false) String authorization) {
        return holders.me(jwt.authenticate(authorization));
    }

    @GetMapping("/{id}")
    public HolderResponse get(@RequestHeader(value = "Authorization", required = false) String authorization,
                              @PathVariable UUID id) {
        return holders.get(jwt.authenticate(authorization), id);
    }
}
