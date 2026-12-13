package com.virtualclassroom.service;

import com.virtualclassroom.model.*;
import com.virtualclassroom.model.enums.*;
import com.virtualclassroom.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ClassroomService {

    private final SubjectRepository subjectRepository;
    private final StudyMaterialRepository materialRepository;
    private final MaterialProgressRepository progressRepository;
    private final DoubtQuestionRepository questionRepository;
    private final DoubtAnswerRepository answerRepository;
    private final DoubtVoteRepository voteRepository;
    private final AnnouncementRepository announcementRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final FileStorageService fileStorageService;
    private final NotificationService notificationService;

    public ClassroomService(SubjectRepository subjectRepository,
                            StudyMaterialRepository materialRepository,
                            MaterialProgressRepository progressRepository,
                            DoubtQuestionRepository questionRepository,
                            DoubtAnswerRepository answerRepository,
                            DoubtVoteRepository voteRepository,
                            AnnouncementRepository announcementRepository,
                            ChatMessageRepository chatMessageRepository,
                            FileStorageService fileStorageService,
                            NotificationService notificationService) {
        this.subjectRepository = subjectRepository;
        this.materialRepository = materialRepository;
        this.progressRepository = progressRepository;
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.voteRepository = voteRepository;
        this.announcementRepository = announcementRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.fileStorageService = fileStorageService;
        this.notificationService = notificationService;
    }

    public List<Subject> getAllSubjects() {
        return subjectRepository.findAllByOrderByBranchAscAcademicYearAscNameAsc();
    }

    public Subject getSubjectById(Long id) {
        return subjectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Subject not found: " + id));
    }

    @Transactional
    public Subject createSubject(String code, String name, Branch branch, AcademicYear year, String description) {
        String upperCode = code.trim().toUpperCase();
        if (subjectRepository.findByCode(upperCode).isPresent()) {
            throw new IllegalArgumentException("Subject code already exists: " + upperCode);
        }
        return subjectRepository.save(new Subject(upperCode, name.trim(), branch, year, description));
    }

    public List<Subject> getSubjectsForBranchAndYear(Branch branch, AcademicYear year) {
        if (branch != null && year != null) {
            return subjectRepository.findByBranchAndAcademicYearOrderByNameAsc(branch, year);
        }
        if (branch != null) {
            return subjectRepository.findByBranchOrderByAcademicYearAscNameAsc(branch);
        }
        return getAllSubjects();
    }

    @Transactional
    public void deleteSubject(Long subjectId) {
        if (!materialRepository.findBySubjectIdOrderByCreatedAtDesc(subjectId).isEmpty()
                || !questionRepository.search(subjectId, null, null).isEmpty()) {
            throw new IllegalStateException("Remove study materials and doubts under this subject before deleting it.");
        }
        subjectRepository.deleteById(subjectId);
    }

    public List<StudyMaterial> searchMaterials(Long subjectId, MaterialType type, Branch branch, String query) {
        return materialRepository.search(subjectId, type, branch, query);
    }

    public List<StudyMaterial> searchMaterials(Long subjectId, MaterialType type, Branch branch, AcademicYear year, String query) {
        return materialRepository.searchWithYear(subjectId, type, branch, year, query);
    }

    public StudyMaterial getMaterialById(Long id) {
        return materialRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Study material not found: " + id));
    }

    @Transactional
    public StudyMaterial uploadMaterial(String title,
                                        String description,
                                        MaterialType type,
                                        Long subjectId,
                                        User uploader,
                                        MultipartFile file,
                                        String externalUrl) {
        Subject subject = getSubjectById(subjectId);
        boolean hasFile = file != null && !file.isEmpty();
        boolean hasUrl = externalUrl != null && !externalUrl.isBlank();

        if (!hasFile && !hasUrl) {
            throw new IllegalArgumentException("Please upload a file or provide an external lecture/video URL.");
        }

        StudyMaterial material = new StudyMaterial();
        material.setTitle(title.trim());
        material.setDescription(description != null ? description.trim() : "");
        material.setType(type);
        material.setSubject(subject);
        material.setUploadedBy(uploader);

        if (hasFile) {
            FileStorageService.StoredFile stored = fileStorageService.store(file, "materials");
            material.setFileName(stored.originalName());
            material.setStoredPath(stored.relativePath());
            material.setContentType(stored.contentType());
            material.setFileSize(stored.size());
        }
        if (hasUrl) {
            material.setExternalUrl(externalUrl.trim());
        }

        StudyMaterial saved = materialRepository.save(material);
        notificationService.notifyStudentsByScope(
                subject.getBranch(),
                subject.getAcademicYear(),
                "New " + type.name() + " in " + subject.getCode(),
                uploader.getFullName() + " uploaded '" + saved.getTitle() + "'",
                "/materials/" + saved.getId(),
                NotificationType.MATERIAL
        );
        return saved;
    }

    @Transactional
    public void deleteMaterial(Long materialId, User actor) {
        StudyMaterial material = getMaterialById(materialId);
        boolean canDelete = actor.getRole() == Role.ADMIN
                || material.getUploadedBy().getId().equals(actor.getId());
        if (!canDelete) {
            throw new IllegalStateException("You are not authorized to delete this material.");
        }
        progressRepository.deleteByMaterialId(materialId);
        fileStorageService.deleteIfExists(material.getStoredPath());
        materialRepository.delete(material);
    }

    public Set<Long> getCompletedMaterialIds(Long studentId) {
        return progressRepository.findByStudentId(studentId).stream()
                .filter(MaterialProgress::isCompleted)
                .map(p -> p.getMaterial().getId())
                .collect(Collectors.toSet());
    }

    @Transactional
    public void toggleMaterialCompletion(User student, Long materialId) {
        StudyMaterial material = getMaterialById(materialId);
        progressRepository.findByStudentIdAndMaterialId(student.getId(), materialId)
                .ifPresentOrElse(
                        existing -> {
                            existing.setCompleted(!existing.isCompleted());
                            progressRepository.save(existing);
                        },
                        () -> progressRepository.save(new MaterialProgress(student, material))
                );
    }

    public List<DoubtQuestion> searchDoubts(Long subjectId, Boolean resolved, String query) {
        return questionRepository.search(subjectId, resolved, query);
    }

    public DoubtQuestion getDoubtById(Long id) {
        return questionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Doubt not found: " + id));
    }

    @Transactional
    public DoubtQuestion askDoubt(String title, String content, Long subjectId, User student) {
        Subject subject = getSubjectById(subjectId);
        DoubtQuestion q = new DoubtQuestion();
        q.setTitle(title.trim());
        q.setContent(content.trim());
        q.setSubject(subject);
        q.setAskedBy(student);
        return questionRepository.save(q);
    }

    @Transactional
    public DoubtAnswer answerDoubt(Long questionId, String content, User author) {
        DoubtQuestion question = getDoubtById(questionId);
        DoubtAnswer answer = new DoubtAnswer();
        answer.setQuestion(question);
        answer.setAuthor(author);
        answer.setContent(content.trim());
        if (author.getRole() == Role.FACULTY || author.getRole() == Role.ADMIN) {
            question.setResolved(true);
            questionRepository.save(question);
        }
        DoubtAnswer saved = answerRepository.save(answer);
        if (!question.getAskedBy().getId().equals(author.getId())) {
            notificationService.notifyUser(
                    question.getAskedBy(),
                    "New Reply on Your Doubt",
                    author.getFullName() + " answered: " + question.getTitle(),
                    "/doubts/" + question.getId(),
                    NotificationType.DOUBT
            );
        }
        return saved;
    }

    @Transactional
    public void upvoteQuestion(Long questionId, User user) {
        if (voteRepository.existsByUserIdAndTargetTypeAndTargetId(user.getId(), "QUESTION", questionId)) {
            return;
        }
        DoubtQuestion q = getDoubtById(questionId);
        q.setUpvotes(q.getUpvotes() + 1);
        questionRepository.save(q);
        voteRepository.save(new DoubtVote(user.getId(), "QUESTION", questionId));
    }

    @Transactional
    public void upvoteAnswer(Long answerId, User user) {
        if (voteRepository.existsByUserIdAndTargetTypeAndTargetId(user.getId(), "ANSWER", answerId)) {
            return;
        }
        DoubtAnswer a = answerRepository.findById(answerId)
                .orElseThrow(() -> new IllegalArgumentException("Answer not found: " + answerId));
        a.setUpvotes(a.getUpvotes() + 1);
        answerRepository.save(a);
        voteRepository.save(new DoubtVote(user.getId(), "ANSWER", answerId));
    }

    @Transactional
    public void markAnswerAccepted(Long answerId, User actor) {
        DoubtAnswer a = answerRepository.findById(answerId)
                .orElseThrow(() -> new IllegalArgumentException("Answer not found: " + answerId));
        DoubtQuestion q = a.getQuestion();
        boolean allowed = actor.getRole() == Role.ADMIN
                || actor.getRole() == Role.FACULTY
                || q.getAskedBy().getId().equals(actor.getId());
        if (!allowed) {
            throw new IllegalStateException("Not authorized to accept this answer.");
        }
        a.setAccepted(true);
        q.setResolved(true);
        answerRepository.save(a);
        questionRepository.save(q);
    }

    @Transactional
    public void deleteQuestion(Long questionId) {
        questionRepository.deleteById(questionId);
    }

    @Transactional
    public void deleteAnswer(Long answerId) {
        answerRepository.deleteById(answerId);
    }

    public List<Announcement> getAllAnnouncements() {
        return announcementRepository.findAllByOrderByPinnedDescCreatedAtDesc();
    }

    @Transactional
    public Announcement postAnnouncement(String title, String content, Branch branch, AcademicYear year, boolean pinned, User author) {
        Announcement a = new Announcement();
        a.setTitle(title.trim());
        a.setContent(content.trim());
        a.setBranch(branch);
        a.setAcademicYear(year);
        a.setPinned(pinned);
        a.setPostedBy(author);
        Announcement saved = announcementRepository.save(a);

        notificationService.notifyStudentsByScope(
                branch,
                year,
                "Announcement: " + saved.getTitle(),
                author.getFullName() + " posted a new notice.",
                "/announcements",
                NotificationType.ANNOUNCEMENT
        );
        return saved;
    }

    @Transactional
    public void deleteAnnouncement(Long id) {
        announcementRepository.deleteById(id);
    }

    public List<ChatMessage> getRecentChatMessages(Long subjectId) {
        return chatMessageRepository.findTop100BySubjectIdOrderBySentAtAsc(subjectId);
    }

    @Transactional
    public ChatMessage saveChatMessage(Long subjectId, User sender, String content) {
        Subject subject = getSubjectById(subjectId);
        ChatMessage msg = new ChatMessage();
        msg.setSubject(subject);
        msg.setSender(sender);
        msg.setContent(content.trim());
        return chatMessageRepository.save(msg);
    }
}
