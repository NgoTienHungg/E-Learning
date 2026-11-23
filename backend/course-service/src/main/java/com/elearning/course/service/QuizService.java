package com.elearning.course.service;

import com.elearning.course.dto.request.QuizQuestionRequest;
import com.elearning.course.dto.request.QuizSubmissionRequest;
import com.elearning.course.dto.response.QuizAttemptHistoryResponse;
import com.elearning.course.dto.response.QuizAttemptResponse;
import com.elearning.course.dto.response.QuizQuestionForStudentResponse;
import com.elearning.course.dto.response.QuizQuestionResponse;
import com.elearning.course.dto.response.QuizSubmissionResponse;
import com.elearning.course.entity.Lesson;
import com.elearning.course.entity.QuizQuestion;
import com.elearning.course.entity.QuizAttempt;
import com.elearning.course.enums.LessonType;
import com.elearning.course.enums.QuizQuestionType;
import com.elearning.course.exception.AppException;
import com.elearning.course.exception.ErrorCode;
import com.elearning.course.repository.*;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class QuizService {
    private static final List<String> HEADERS = List.of(
            "STT", "Nội dung câu hỏi", "Độ khó (EASY/MEDIUM/HARD)", "Loại (SINGLE/MULTIPLE)",
            "Đáp án A", "Đáp án B", "Đáp án C", "Đáp án D", "Đáp án đúng (Ghi chữ cái, vd: A hoặc A,C)"
    );
    private static final Pattern ANSWER_PATTERN = Pattern.compile("[A-D](,[A-D])*");
    private static final int MAX_IMPORT_QUESTIONS = 500;

    private final LessonRepository lessonRepository;
    private final QuizQuestionRepository quizQuestionRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final EnrollmentService enrollmentService;

    @Transactional(readOnly = true)
    public List<QuizQuestionResponse> getTeacherQuestions(String lessonId, String teacherId) {
        Lesson lesson = getOwnedQuiz(lessonId, teacherId);
        return quizQuestionRepository.findByLessonIdOrderByOrderIndexAsc(lesson.getId()).stream()
                .map(this::toTeacherResponse)
                .toList();
    }

    @Transactional
    public QuizQuestionResponse createQuestion(String lessonId, QuizQuestionRequest request, String teacherId) {
        Lesson lesson = getOwnedQuiz(lessonId, teacherId);
        validateQuestion(request, "Câu hỏi");
        if (quizQuestionRepository.findByLessonIdOrderByOrderIndexAsc(lessonId).size() >= MAX_IMPORT_QUESTIONS) {
            throw new AppException(ErrorCode.INVALID_DATA, "Mỗi quiz tối đa 500 câu hỏi.");
        }
        int orderIndex = nextQuestionIndex(lessonId);
        QuizQuestion question = toEntity(request, lesson);
        question.setOrderIndex(orderIndex);
        return toTeacherResponse(quizQuestionRepository.save(question));
    }

    @Transactional
    public QuizQuestionResponse updateQuestion(
            String lessonId, String questionId, QuizQuestionRequest request, String teacherId) {
        Lesson lesson = getOwnedQuiz(lessonId, teacherId);
        QuizQuestion question = quizQuestionRepository.findByIdAndLessonId(questionId, lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_DATA, "Không tìm thấy câu hỏi trong quiz này."));
        validateQuestion(request, "Câu hỏi");
        applyRequest(question, request);
        return toTeacherResponse(quizQuestionRepository.save(question));
    }

    @Transactional
    public void deleteQuestion(String lessonId, String questionId, String teacherId) {
        getOwnedQuiz(lessonId, teacherId);
        QuizQuestion question = quizQuestionRepository.findByIdAndLessonId(questionId, lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_DATA, "Không tìm thấy câu hỏi trong quiz này."));
        quizQuestionRepository.delete(question);
    }

    @Transactional
    public void deleteAllQuestions(String lessonId, String teacherId) {
        getOwnedQuiz(lessonId, teacherId);
        quizQuestionRepository.deleteAll(quizQuestionRepository.findByLessonIdOrderByOrderIndexAsc(lessonId));
    }

    @Transactional
    public QuizAttemptResponse startStudentQuiz(String lessonId, String studentId) {
        Lesson lesson = getQuizLesson(lessonId);
        requireEnrollment(lesson, studentId);
        List<QuizQuestion> questionBank = new ArrayList<>(
                quizQuestionRepository.findByLessonIdOrderByOrderIndexAsc(lessonId));
        int questionCount = lesson.getQuizQuestionCount() == null || lesson.getQuizQuestionCount() < 1
                ? 10 : lesson.getQuizQuestionCount();
        if (questionBank.size() < questionCount) {
            throw new AppException(ErrorCode.INVALID_DATA,
                    "Ngân hàng hiện có " + questionBank.size() + " câu, chưa đủ " + questionCount + " câu theo cấu hình.");
        }

        Collections.shuffle(questionBank);
        List<QuizQuestion> selectedQuestions = questionBank.subList(0, questionCount);
        int timeLimitSeconds = lesson.getDuration() == null || lesson.getDuration() < 60
                || lesson.getDuration() > 10800
                ? 1800 : lesson.getDuration();
        LocalDateTime startedAt = LocalDateTime.now();
        String questionSnapshot = selectedQuestions.stream()
                .map(question -> question.getId() + "|" + question.getType().name() + "|" + question.getCorrectAnswers())
                .collect(java.util.stream.Collectors.joining(";"));
        QuizAttempt attempt = quizAttemptRepository.save(QuizAttempt.builder()
                .lesson(lesson)
                .studentId(studentId)
                .questionSnapshot(questionSnapshot)
                .startedAt(startedAt)
                .timeLimitSeconds(timeLimitSeconds)
                .build());

        return QuizAttemptResponse.builder()
                .attemptId(attempt.getId())
                .startedAt(startedAt)
                .expiresAt(startedAt.plusSeconds(timeLimitSeconds)
                        .atZone(ZoneId.systemDefault()).toOffsetDateTime())
                .timeLimitSeconds(timeLimitSeconds)
                .questions(selectedQuestions.stream().map(this::toStudentResponse).toList())
                .build();
    }

    @Transactional(readOnly = true)
    public List<QuizAttemptHistoryResponse> getStudentQuizHistory(String lessonId, String studentId) {
        Lesson lesson = getQuizLesson(lessonId);
        requireEnrollment(lesson, studentId);
        return quizAttemptRepository
                .findTop20ByLessonIdAndStudentIdAndSubmittedAtIsNotNullOrderBySubmittedAtDesc(lessonId, studentId)
                .stream()
                .map(attempt -> QuizAttemptHistoryResponse.builder()
                        .attemptId(attempt.getId())
                        .correctCount(attempt.getCorrectCount())
                        .incorrectCount(attempt.getIncorrectCount())
                        .unansweredCount(attempt.getUnansweredCount())
                        .totalQuestions(attempt.getCorrectCount() + attempt.getIncorrectCount()
                                + attempt.getUnansweredCount())
                        .scorePercentage(attempt.getScorePercentage())
                        .elapsedSeconds(attempt.getElapsedSeconds())
                        .submittedAt(attempt.getSubmittedAt()
                                .atZone(ZoneId.systemDefault()).toOffsetDateTime())
                        .build())
                .toList();
    }

    @Transactional
    public QuizSubmissionResponse submitAnswers(String lessonId, QuizSubmissionRequest request, String studentId) {
        Lesson lesson = getQuizLesson(lessonId);
        requireEnrollment(lesson, studentId);
        QuizAttempt attempt = quizAttemptRepository
                .findByIdAndStudentIdAndLessonId(request.getAttemptId(), studentId, lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_DATA, "Không tìm thấy lượt làm quiz này."));
        if (attempt.getSubmittedAt() != null) {
            throw new AppException(ErrorCode.INVALID_DATA, "Lượt làm quiz này đã được nộp.");
        }

        Map<String, QuestionSnapshot> questions = parseQuestionSnapshot(attempt.getQuestionSnapshot());
        Map<String, Set<String>> submitted = new HashMap<>();
        Set<String> seenQuestionIds = new HashSet<>();
        for (QuizSubmissionRequest.Answer answer : request.getAnswers()) {
            if (answer.getQuestionId() == null || !questions.containsKey(answer.getQuestionId())
                    || answer.getSelectedAnswers() == null
                    || !seenQuestionIds.add(answer.getQuestionId())) {
                throw new AppException(ErrorCode.INVALID_DATA, "Câu trả lời không thuộc lượt làm quiz này.");
            }
            if (answer.getSelectedAnswers().isEmpty()) {
                continue;
            }
            Set<String> selected = normalizeAnswers(answer.getSelectedAnswers());
            if (selected.size() != answer.getSelectedAnswers().size()
                    || selected.stream().anyMatch(key -> !Set.of("A", "B", "C", "D").contains(key))) {
                throw new AppException(ErrorCode.INVALID_DATA, "Đáp án chỉ được ghi các chữ cái A, B, C hoặc D.");
            }
            submitted.put(answer.getQuestionId(), selected);
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiresAt = attempt.getStartedAt().plusSeconds(attempt.getTimeLimitSeconds());
        boolean beyondSubmissionGrace = now.isAfter(expiresAt.plusSeconds(5));
        int correctCount = 0;
        int answeredCount = 0;
        for (Map.Entry<String, QuestionSnapshot> entry : questions.entrySet()) {
            Set<String> selected = beyondSubmissionGrace ? null : submitted.get(entry.getKey());
            if (selected == null) {
                continue;
            }
            answeredCount++;
            boolean validSelectionCount = entry.getValue().type() == QuizQuestionType.SINGLE
                    ? selected.size() == 1 : selected.size() >= 2;
            if (validSelectionCount && selected.equals(entry.getValue().correctAnswers())) {
                correctCount++;
            }
        }

        int totalQuestions = questions.size();
        if (totalQuestions == 0) {
            throw new AppException(ErrorCode.INVALID_DATA, "Lượt làm quiz không có câu hỏi.");
        }
        int incorrectCount = answeredCount - correctCount;
        int unansweredCount = totalQuestions - answeredCount;
        int elapsedSeconds = (int) Math.min(
                Duration.between(attempt.getStartedAt(), now).getSeconds(),
                Duration.between(attempt.getStartedAt(), expiresAt).getSeconds());
        LocalDateTime submittedAt = now.isAfter(expiresAt) ? expiresAt : now;
        BigDecimal percentage = BigDecimal.valueOf(correctCount * 100.0 / totalQuestions)
                .setScale(2, RoundingMode.HALF_UP);
        attempt.setSubmittedAt(submittedAt);
        attempt.setElapsedSeconds(Math.max(0, elapsedSeconds));
        attempt.setCorrectCount(correctCount);
        attempt.setIncorrectCount(incorrectCount);
        attempt.setUnansweredCount(unansweredCount);
        attempt.setScorePercentage(percentage);
        quizAttemptRepository.save(attempt);
        enrollmentService.completeQuiz(lessonId, studentId);
        return QuizSubmissionResponse.builder()
                .correctCount(correctCount)
                .incorrectCount(incorrectCount)
                .unansweredCount(unansweredCount)
                .totalQuestions(totalQuestions)
                .scorePercentage(percentage)
                .elapsedSeconds(Math.max(0, elapsedSeconds))
                .submittedAt(submittedAt.atZone(ZoneId.systemDefault()).toOffsetDateTime())
                .build();
    }

    private Map<String, QuestionSnapshot> parseQuestionSnapshot(String snapshot) {
        Map<String, QuestionSnapshot> questions = new LinkedHashMap<>();
        for (String item : snapshot.split(";")) {
            String[] fields = item.split("\\|", 3);
            if (fields.length != 3) {
                throw new AppException(ErrorCode.INVALID_DATA, "Dữ liệu lượt làm quiz không hợp lệ.");
            }
            Set<String> correctAnswers = new HashSet<>(List.of(fields[2].split(",")));
            questions.put(fields[0], new QuestionSnapshot(QuizQuestionType.valueOf(fields[1]), correctAnswers));
        }
        return questions;
    }

    private static final class QuestionSnapshot {
        private final QuizQuestionType type;
        private final Set<String> correctAnswers;

        private QuestionSnapshot(QuizQuestionType type, Set<String> correctAnswers) {
            this.type = type;
            this.correctAnswers = correctAnswers;
        }

        private QuizQuestionType type() {
            return type;
        }

        private Set<String> correctAnswers() {
            return correctAnswers;
        }
    }

    public byte[] createTemplate() {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet questions = workbook.createSheet("Câu hỏi");
            Row header = questions.createRow(0);
            for (int i = 0; i < HEADERS.size(); i++) {
                header.createCell(i, CellType.STRING).setCellValue(HEADERS.get(i));
                questions.setColumnWidth(i, i == 1 || i == 8 ? 9000 : 5500);
            }
            header.setHeightInPoints(34);
            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            headerStyle.setFont(font);
            headerStyle.setWrapText(true);
            for (Cell cell : header) {
                cell.setCellStyle(headerStyle);
            }
            questions.createFreezePane(0, 1);
            questions.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, HEADERS.size() - 1));

            Sheet guide = workbook.createSheet("Hướng dẫn");
            guide.createRow(0).createCell(0).setCellValue("Tất cả 9 cột cần được điền cho mỗi câu hỏi.");
            guide.createRow(1).createCell(0).setCellValue("Độ khó: EASY, MEDIUM hoặc HARD.");
            guide.createRow(2).createCell(0).setCellValue("Loại: SINGLE (chọn 1 đáp án) hoặc MULTIPLE (chọn từ 2 đáp án).");
            guide.createRow(3).createCell(0).setCellValue("Đáp án đúng ghi chữ cái, ví dụ A hoặc A,C; không có khoảng trắng.");
            guide.setColumnWidth(0, 18000);

            workbook.write(output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Không thể tạo file mẫu Excel.", e);
        }
    }

    @Transactional
    public List<QuizQuestionResponse> importQuestions(String lessonId, MultipartFile file, String teacherId) {
        Lesson lesson = getOwnedQuiz(lessonId, teacherId);
        if (file == null || file.isEmpty() || file.getOriginalFilename() == null
                || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new AppException(ErrorCode.INVALID_DATA, "Vui lòng tải lên file Excel .xlsx có dữ liệu.");
        }
        if (file.getSize() > 5 * 1024 * 1024) {
            throw new AppException(ErrorCode.INVALID_DATA, "File Excel không được vượt quá 5 MB.");
        }

        List<QuizQuestion> questions = parseWorkbook(file, lesson, nextQuestionIndex(lessonId));
        if (questions.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_DATA, "File Excel chưa có câu hỏi nào.");
        }
        if (quizQuestionRepository.findByLessonIdOrderByOrderIndexAsc(lessonId).size() + questions.size() > MAX_IMPORT_QUESTIONS) {
            throw new AppException(ErrorCode.INVALID_DATA, "Mỗi quiz tối đa 500 câu hỏi.");
        }
        return quizQuestionRepository.saveAll(questions).stream().map(this::toTeacherResponse).toList();
    }

    private List<QuizQuestion> parseWorkbook(MultipartFile file, Lesson lesson, int firstOrderIndex) {
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new AppException(ErrorCode.INVALID_DATA, "File Excel không có sheet câu hỏi.");
            }
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            Row header = sheet.getRow(0);
            for (int column = 0; column < HEADERS.size(); column++) {
                String actual = cellValue(header, column, formatter, evaluator);
                if (!HEADERS.get(column).equals(actual)) {
                    throw new AppException(ErrorCode.INVALID_DATA,
                            "Tên cột " + (column + 1) + " phải là: " + HEADERS.get(column));
                }
            }
            if (header.getLastCellNum() != HEADERS.size()) {
                throw new AppException(ErrorCode.INVALID_DATA, "File Excel phải có chính xác 9 cột theo mẫu.");
            }

            List<QuizQuestion> questions = new ArrayList<>();
            for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (isBlankRow(row, formatter, evaluator)) {
                    continue;
                }
                if (row.getLastCellNum() > HEADERS.size()) {
                    throw rowError(rowIndex, "Câu hỏi phải có chính xác 9 cột theo mẫu.");
                }
                int expectedNumber = questions.size() + 1;
                String index = cellValue(row, 0, formatter, evaluator);
                if (!Integer.toString(expectedNumber).equals(index)) {
                    throw rowError(rowIndex, "STT phải là số thứ tự liên tục bắt đầu từ 1.");
                }
                if (questions.size() >= MAX_IMPORT_QUESTIONS) {
                    throw rowError(rowIndex, "File vượt quá giới hạn 500 câu hỏi.");
                }

                QuizQuestionRequest request = QuizQuestionRequest.builder()
                        .questionText(cellValue(row, 1, formatter, evaluator))
                        .difficulty(parseDifficulty(cellValue(row, 2, formatter, evaluator), rowIndex))
                        .type(parseType(cellValue(row, 3, formatter, evaluator), rowIndex))
                        .answerA(cellValue(row, 4, formatter, evaluator))
                        .answerB(cellValue(row, 5, formatter, evaluator))
                        .answerC(cellValue(row, 6, formatter, evaluator))
                        .answerD(cellValue(row, 7, formatter, evaluator))
                        .correctAnswers(cellValue(row, 8, formatter, evaluator))
                        .build();
                validateQuestion(request, "Dòng " + (rowIndex + 1));
                QuizQuestion question = toEntity(request, lesson);
                question.setOrderIndex(firstOrderIndex + questions.size());
                questions.add(question);
            }
            return questions;
        } catch (IOException e) {
            throw new AppException(ErrorCode.INVALID_DATA, "Không thể đọc file Excel. Vui lòng dùng đúng mẫu .xlsx.");
        }
    }

    private String cellValue(Row row, int column, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (row == null || row.getCell(column) == null) {
            return "";
        }
        return formatter.formatCellValue(row.getCell(column), evaluator).trim();
    }

    private boolean isBlankRow(Row row, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (row == null) return true;
        for (int column = 0; column < HEADERS.size(); column++) {
            if (!cellValue(row, column, formatter, evaluator).isBlank()) return false;
        }
        return true;
    }

    private com.elearning.course.enums.QuizDifficulty parseDifficulty(String value, int rowIndex) {
        try {
            return com.elearning.course.enums.QuizDifficulty.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw rowError(rowIndex, "Độ khó chỉ nhận EASY, MEDIUM hoặc HARD.");
        }
    }

    private QuizQuestionType parseType(String value, int rowIndex) {
        try {
            return QuizQuestionType.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw rowError(rowIndex, "Loại chỉ nhận SINGLE hoặc MULTIPLE.");
        }
    }

    private void validateQuestion(QuizQuestionRequest request, String rowLabel) {
        if (request.getQuestionText() == null || request.getQuestionText().isBlank()) {
            throw new AppException(ErrorCode.INVALID_DATA, rowLabel + ": nội dung câu hỏi không được để trống.");
        }
        if (request.getDifficulty() == null || request.getType() == null) {
            throw new AppException(ErrorCode.INVALID_DATA, rowLabel + ": độ khó và loại câu hỏi là bắt buộc.");
        }
        List<String> options = Arrays.asList(request.getAnswerA(), request.getAnswerB(), request.getAnswerC(), request.getAnswerD());
        if (options.stream().anyMatch(option -> option == null || option.isBlank())) {
            throw new AppException(ErrorCode.INVALID_DATA, rowLabel + ": cả 4 đáp án A, B, C, D đều bắt buộc.");
        }
        if (request.getCorrectAnswers() == null
                || !ANSWER_PATTERN.matcher(request.getCorrectAnswers().trim().toUpperCase(Locale.ROOT)).matches()) {
            throw new AppException(ErrorCode.INVALID_DATA,
                    rowLabel + ": đáp án chỉ chấp nhận 1 trong 4 đáp án A B C D hoặc A,C (nếu nhiều đáp án).");
        }
        List<String> answerList = List.of(request.getCorrectAnswers().trim().toUpperCase(Locale.ROOT).split(","));
        Set<String> answers = new HashSet<>(answerList);
        if (answers.size() != answerList.size()) {
            throw new AppException(ErrorCode.INVALID_DATA, rowLabel + ": không được lặp lại đáp án đúng.");
        }
        if ((request.getType() == QuizQuestionType.SINGLE && answers.size() != 1)
                || (request.getType() == QuizQuestionType.MULTIPLE && answers.size() < 2)) {
            throw new AppException(ErrorCode.INVALID_DATA, rowLabel + ": số đáp án đúng không phù hợp với loại câu hỏi.");
        }
        if (request.getQuestionText().length() > 2000
                || options.stream().anyMatch(option -> option.length() > 1000)) {
            throw new AppException(ErrorCode.INVALID_DATA, rowLabel + ": nội dung câu hỏi hoặc đáp án vượt quá giới hạn.");
        }
    }

    private AppException rowError(int rowIndex, String message) {
        return new AppException(ErrorCode.INVALID_DATA, "Dòng " + (rowIndex + 1) + ": " + message);
    }

    private Set<String> normalizeAnswers(List<String> answers) {
        Set<String> normalized = new HashSet<>();
        for (String answer : answers) {
            if (answer == null || answer.isBlank()) {
                throw new AppException(ErrorCode.INVALID_DATA, "Đáp án không được để trống.");
            }
            normalized.add(answer.trim().toUpperCase(Locale.ROOT));
        }
        if (normalized.size() != answers.size()) {
            throw new AppException(ErrorCode.INVALID_DATA, "Không được chọn lặp lại cùng một đáp án.");
        }
        return normalized;
    }

    private Lesson getOwnedQuiz(String lessonId, String teacherId) {
        Lesson lesson = getQuizLesson(lessonId);
        if (!lesson.getChapter().getCourse().getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }
        return lesson;
    }

    private Lesson getQuizLesson(String lessonId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));
        if (lesson.getType() != LessonType.QUIZ) {
            throw new AppException(ErrorCode.INVALID_DATA, "Bài học này không phải quiz.");
        }
        return lesson;
    }

    private int nextQuestionIndex(String lessonId) {
        return quizQuestionRepository.findTopByLessonIdOrderByOrderIndexDesc(lessonId)
                .map(question -> question.getOrderIndex() + 1)
                .orElse(1);
    }

    private void requireEnrollment(Lesson lesson, String studentId) {
        if (!enrollmentRepository.existsByStudentIdAndCourseId(studentId, lesson.getChapter().getCourse().getId())) {
            throw new AppException(ErrorCode.NOT_ENROLLED);
        }
    }

    private QuizQuestion toEntity(QuizQuestionRequest request, Lesson lesson) {
        QuizQuestion question = QuizQuestion.builder().lesson(lesson).build();
        applyRequest(question, request);
        return question;
    }

    private void applyRequest(QuizQuestion question, QuizQuestionRequest request) {
        question.setQuestionText(request.getQuestionText().trim());
        question.setDifficulty(request.getDifficulty());
        question.setType(request.getType());
        question.setAnswerA(request.getAnswerA().trim());
        question.setAnswerB(request.getAnswerB().trim());
        question.setAnswerC(request.getAnswerC().trim());
        question.setAnswerD(request.getAnswerD().trim());
        question.setCorrectAnswers(String.join(",", new TreeSet<>(List.of(
                request.getCorrectAnswers().trim().toUpperCase(Locale.ROOT).split(",")))));
    }

    private QuizQuestionResponse toTeacherResponse(QuizQuestion question) {
        return QuizQuestionResponse.builder()
                .id(question.getId())
                .questionText(question.getQuestionText())
                .difficulty(question.getDifficulty())
                .type(question.getType())
                .answerA(question.getAnswerA())
                .answerB(question.getAnswerB())
                .answerC(question.getAnswerC())
                .answerD(question.getAnswerD())
                .correctAnswers(question.getCorrectAnswers())
                .build();
    }

    private QuizQuestionForStudentResponse toStudentResponse(QuizQuestion question) {
        return QuizQuestionForStudentResponse.builder()
                .id(question.getId())
                .questionText(question.getQuestionText())
                .difficulty(question.getDifficulty())
                .type(question.getType())
                .answerA(question.getAnswerA())
                .answerB(question.getAnswerB())
                .answerC(question.getAnswerC())
                .answerD(question.getAnswerD())
                .build();
    }
}
