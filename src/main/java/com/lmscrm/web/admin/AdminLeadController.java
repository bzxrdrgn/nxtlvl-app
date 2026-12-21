package com.lmscrm.web.admin;

import com.lmscrm.domain.Lead;
import com.lmscrm.domain.LeadStage;
import com.lmscrm.repository.CourseRepository;
import com.lmscrm.repository.LeadRepository;
import com.lmscrm.service.NotFoundException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** CRM sales pipeline: potential clients from first message to signed contract (or dismissed). */
@Controller
@RequestMapping("/admin/leads")
public class AdminLeadController {

    private final LeadRepository leads;
    private final CourseRepository courses;

    public AdminLeadController(LeadRepository leads, CourseRepository courses) {
        this.leads = leads;
        this.courses = courses;
    }

    public record Column(LeadStage stage, List<Lead> leads) {}

    @GetMapping
    public String board(Model model) {
        List<Column> columns = java.util.Arrays.stream(LeadStage.values())
                .map(s -> new Column(s, leads.findByStageOrderByStageChangedAtDesc(s))).toList();
        model.addAttribute("columns", columns);
        model.addAttribute("stages", LeadStage.values());
        model.addAttribute("total", leads.count());
        return "admin/leads";
    }

    @GetMapping("/new")
    public String createForm(Model model) { return form(model, new Lead()); }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) { return form(model, get(id)); }

    private String form(Model model, Lead l) {
        model.addAttribute("lead", l);
        model.addAttribute("stages", LeadStage.values());
        model.addAttribute("courses", courses.findAllByOrderByTitleAsc());
        return "admin/lead-form";
    }

    private Lead get(Long id) { return leads.findById(id).orElseThrow(() -> new NotFoundException("Lead")); }

    @PostMapping("/save")
    public String save(@RequestParam(required = false) Long id, @RequestParam String fullName,
                       @RequestParam(required = false) String email, @RequestParam(required = false) String phone,
                       @RequestParam(required = false) String source, @RequestParam(required = false) Long courseId,
                       @RequestParam LeadStage stage, @RequestParam(required = false) String notes,
                       Model model, RedirectAttributes ra) {
        Lead l = id == null ? new Lead() : get(id);
        l.setFullName(fullName == null ? null : fullName.trim());
        l.setEmail(email);
        l.setPhone(phone);
        l.setSource(source);
        l.setCourse(courseId == null ? null : courses.findById(courseId).orElse(null));
        l.setStage(stage);
        l.setNotes(notes);
        if (l.getFullName() == null || l.getFullName().isBlank()) {
            model.addAttribute("error", "Enter the person's name.");
            return form(model, l);
        }
        leads.save(l);
        ra.addFlashAttribute("success", "Saved " + l.getFullName() + ".");
        return "redirect:/admin/leads";
    }

    @PostMapping("/{id}/stage")
    public String stage(@PathVariable Long id, @RequestParam LeadStage stage, RedirectAttributes ra) {
        Lead l = get(id);
        l.setStage(stage);
        leads.save(l);
        ra.addFlashAttribute("success", l.getFullName() + ": " + stage.getLabel() + ".");
        return "redirect:/admin/leads";
    }

    /** Drag and drop on the board: moves a card without reloading the page. */
    @PostMapping(value = "/{id}/stage", headers = "X-Requested-With=fetch")
    @ResponseBody
    public java.util.Map<String, Object> stageFromBoard(@PathVariable Long id, @RequestParam LeadStage stage) {
        Lead l = get(id);
        l.setStage(stage);
        leads.save(l);
        java.util.Map<String, Object> counts = new java.util.LinkedHashMap<>();
        for (LeadStage s : LeadStage.values()) counts.put(s.name(), leads.countByStage(s));
        return java.util.Map.of("id", id, "stage", stage.name(), "signed", stage == LeadStage.SIGNED && l.getStudent() == null,
                "counts", counts);
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        leads.deleteById(id);
        ra.addFlashAttribute("success", "Lead deleted.");
        return "redirect:/admin/leads";
    }
}
