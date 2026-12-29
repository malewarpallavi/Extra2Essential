package com.Extra2Essentials.Extra2Essentials.controller;

import com.Extra2Essentials.Extra2Essentials.model.*;
import com.Extra2Essentials.Extra2Essentials.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/csr")
@RequiredArgsConstructor
public class CsrController {

    private final CsrActivityRepository activities;
    private final UserRepository users;
    private final DonationRepository donations;

    @Value("${gemini.api-key:}") private String apiKey;
    @Value("${gemini.model:gemini-3.8-flash}") private String model;

    private User company(Authentication auth) {
        return users.findByEmail(auth.getName())
                .filter(u -> u.getRole() == Role.CORPORATE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    @GetMapping("/activities")
    public List<CsrActivity> list(Authentication auth) {
        return activities.findByCompanyIdOrderByDateDesc(company(auth).getId());
    }

    @PostMapping("/activities")
    public CsrActivity add(@RequestBody CsrActivity a, Authentication auth) {
        User c = company(auth);
        if (a.getAmount() <= 0 || a.getDate() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount and date are required");
        a.setId(null);
        a.setCompanyId(c.getId());
        CsrActivity saved = activities.save(a);
        c.setCsrSpent(list(auth).stream().mapToDouble(CsrActivity::getAmount).sum());
        users.save(c);
        return saved;
    }

    @PostMapping("/report")
    public Map<String, String> report(@RequestBody Map<String, String> body, Authentication auth) {
        User c = company(auth);
        int year = Integer.parseInt(body.getOrDefault("year", "2026-27").substring(0, 4));
        List<CsrActivity> rows = activities.findByCompanyIdAndDateBetweenOrderByDateDesc(
                c.getId(), LocalDate.of(year, 4, 1), LocalDate.of(year + 1, 3, 31));
        double spent = rows.stream().mapToDouble(CsrActivity::getAmount).sum();
        double budget = c.getCsrBudget() == null ? 0 : c.getCsrBudget() * 1e7;

        StringBuilder facts = new StringBuilder()
                .append(body.getOrDefault("type", "CSR Report")).append(", FY ").append(year).append('-').append((year + 1) % 100)
                .append("\nCompany: ").append(c.getCompanyName() != null ? c.getCompanyName() : c.getName())
                .append("\nIndustry: ").append(Objects.toString(c.getIndustry(), "Not provided"))
                .append(String.format("%nCSR budget: Rs %,.0f%nRecorded spend: Rs %,.0f%nUnspent: Rs %,.0f", budget, spent, Math.max(budget - spent, 0)))
                .append("\nSurplus listings (all time): ").append(donations.findByDonorId(c.getId()).size())
                .append("\n\nActivities:\n");
        rows.forEach(a -> facts.append(String.format("- %s | %s | Rs %,.0f | %s | %s%n", a.getDate(), a.getType(),
                a.getAmount(), Objects.toString(a.getNgo(), ""), Objects.toString(a.getDescription(), ""))));

        String ai = ask("Write a CSR report draft using only the facts below. Do not invent figures, "
                + "beneficiaries or legal conclusions. Mark missing information as such.\n\n" + facts);
        return ai != null ? Map.of("report", ai, "source", "ai")
                : Map.of("report", facts.toString(), "source", "data-only");
    }

    @PostMapping("/match")
    public Map<String, String> match(@RequestBody Map<String, String> body, Authentication auth) {
        company(auth);
        String ai = ask("A company wants to donate: " + body.get("description") + " in " + body.get("city")
                + ". Suggest the NGO type, packaging, pickup timing and handling.");
        return Map.of("suggestion", ai != null ? ai : "AI is unavailable. Check GEMINI_API_KEY.");
    }

    private String ask(String prompt) {
        if (apiKey.isBlank()) return null;
        try {
            Map<?, ?> res = RestClient.create().post()
                    .uri("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent")
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("contents", List.of(Map.of("parts", List.of(Map.of("text", prompt))))))
                    .retrieve().body(Map.class);
            Map<?, ?> content = (Map<?, ?>) ((Map<?, ?>) ((List<?>) res.get("candidates")).get(0)).get("content");
            return (String) ((Map<?, ?>) ((List<?>) content.get("parts")).get(0)).get("text");
        } catch (Exception e) {
            return null;
        }
    }
}
