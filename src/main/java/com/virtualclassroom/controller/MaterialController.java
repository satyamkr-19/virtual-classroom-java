package com.virtualclassroom.controller;

import com.virtualclassroom.model.StudyMaterial;
import com.virtualclassroom.model.User;
import com.virtualclassroom.model.enums.AcademicYear;
import com.virtualclassroom.model.enums.Branch;
import com.virtualclassroom.model.enums.MaterialType;
import com.virtualclassroom.service.ClassroomService;
import com.virtualclassroom.service.FileStorageService;
import com.virtualclassroom.service.UserService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/materials")
public class MaterialController {

    private final ClassroomService classroomService;
    private final UserService userService;
    private final FileStorageService fileStorageService;

    public MaterialController(ClassroomService classroomService,
                              UserService userService,
                              FileStorageService fileStorageService) {
        this.classroomService = classroomService;
        this.userService = userService;
        this.fileStorageService = fileStorageService;
    }

    @GetMapping
    public String listMaterials(@RequestParam(required = false) Long subjectId,
                                @RequestParam(required = false) MaterialType type,
                                @RequestParam(required = false) Branch branch,
                                @RequestParam(required = false) AcademicYear year,
                                @RequestParam(required = false) String q,
                                Authentication authentication,
                                Model model) {
        User user = userService.getByUsername(authentication.getName());
        model.addAttribute("materials", classroomService.searchMaterials(subjectId, type, branch, year, q));
        model.addAttribute("subjects", classroomService.getAllSubjects());
        model.addAttribute("types", MaterialType.values());
        model.addAttribute("branches", Branch.values());
        model.addAttribute("years", AcademicYear.values());
        model.addAttribute("selectedSubjectId", subjectId);
        model.addAttribute("selectedType", type);
        model.addAttribute("selectedBranch", branch);
        model.addAttribute("selectedYear", year);
        model.addAttribute("searchQuery", q);
        model.addAttribute("completedIds", classroomService.getCompletedMaterialIds(user.getId()));
        return "materials/list";
    }

    @GetMapping("/{id}")
    public String viewMaterial(@PathVariable Long id, Authentication authentication, Model model) {
        User user = userService.getByUsername(authentication.getName());
        StudyMaterial material = classroomService.getMaterialById(id);
        model.addAttribute("material", material);
        model.addAttribute("isCompleted", classroomService.getCompletedMaterialIds(user.getId()).contains(id));
        return "materials/detail";
    }

    @PostMapping("/upload")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String uploadMaterial(@RequestParam String title,
                                 @RequestParam(required = false) String description,
                                 @RequestParam MaterialType type,
                                 @RequestParam Long subjectId,
                                 @RequestParam(required = false) MultipartFile file,
                                 @RequestParam(required = false) String externalUrl,
                                 Authentication authentication,
                                 RedirectAttributes redirectAttributes) {
        try {
            User uploader = userService.getByUsername(authentication.getName());
            classroomService.uploadMaterial(title, description, type, subjectId, uploader, file, externalUrl);
            redirectAttributes.addFlashAttribute("successMsg", "Study material uploaded successfully.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/materials";
    }

    @PostMapping("/{id}/toggle-complete")
    public String toggleComplete(@PathVariable Long id,
                                 @RequestParam(defaultValue = "list") String redirectTo,
                                 Authentication authentication) {
        User user = userService.getByUsername(authentication.getName());
        classroomService.toggleMaterialCompletion(user, id);
        return "detail".equals(redirectTo) ? "redirect:/materials/" + id : "redirect:/materials";
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasAnyRole('FACULTY', 'ADMIN')")
    public String deleteMaterial(@PathVariable Long id,
                                 Authentication authentication,
                                 RedirectAttributes redirectAttributes) {
        try {
            User actor = userService.getByUsername(authentication.getName());
            classroomService.deleteMaterial(id, actor);
            redirectAttributes.addFlashAttribute("successMsg", "Study material deleted.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMsg", ex.getMessage());
        }
        return "redirect:/materials";
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> serveFile(@PathVariable Long id,
                                              @RequestParam(defaultValue = "false") boolean download) {
        StudyMaterial material = classroomService.getMaterialById(id);
        if (!material.isLocalFile()) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = fileStorageService.loadAsResource(material.getStoredPath());
        String contentType = material.getContentType() != null
                ? material.getContentType()
                : MediaType.APPLICATION_OCTET_STREAM_VALUE;
        String disposition = (download ? "attachment" : "inline") + "; filename=\"" + material.getFileName() + "\"";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .body(resource);
    }
}
