export type CourseLevel = 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED';
export type PublishStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';
export type LessonType = 'VIDEO' | 'DOCUMENT' | 'QUIZ';
export type VideoStatus = 'PENDING' | 'READY' | 'FAILED';
export type EnrollmentStatus = 'ACTIVE' | 'COMPLETED' | 'CANCELLED';
export type CompletionStatus = 'IN_PROGRESS' | 'COMPLETED';
export type QuizDifficulty = 'EASY' | 'MEDIUM' | 'HARD';
export type QuizQuestionType = 'SINGLE' | 'MULTIPLE';

export interface Course {
  id: string;
  teacherId: string;
  title: string;
  description: string;
  thumbnailUrl: string | null;
  createdAt: string;
  updatedAt: string;
  level: CourseLevel;
  tags: string[];
  isFree: boolean;
  price: number;
  allowSeeking: boolean;
  publishStatus: PublishStatus;
}

export interface Lesson {
  id: string;
  chapterId: string;
  title: string;
  type: LessonType;
  videoUrl?: string;
  videoStatus?: VideoStatus;
  documentUrl?: string;
  duration?: number;
  quizQuestionCount?: number;
  orderIndex: number;
  isPreview: boolean;
  allowSeeking: boolean;
}

export interface Chapter {
  id: string;
  courseId: string;
  title: string;
  orderIndex: number;
  lessons: Lesson[];
}

export interface CourseCurriculum {
  id: string;
  title: string;
  teacherId: string;
  chapters: Chapter[];
}

export interface CourseReview {
  id: string;
  courseId: string;
  studentId: string;
  rating: number;
  comment: string;
  createdAt: string;
  updatedAt: string;
}

export interface Enrollment {
  id: string;
  studentId: string;
  studentName?: string;
  courseId: string;
  courseTitle: string;
  courseThumbnailUrl?: string;
  progressPercentage: number;
  enrollmentStatus: EnrollmentStatus;
  enrolledAt: string;
  updatedAt: string;
}

export interface LearningProgress {
  id: string;
  lessonId: string;
  lessonTitle: string;
  orderIndex: number;
  type: LessonType;
  videoUrl?: string;
  videoStatus?: VideoStatus;
  documentUrl?: string;
  duration?: number;
  quizQuestionCount?: number;
  isPreview: boolean;
  allowSeeking: boolean;
  completionStatus: CompletionStatus;
  completedAt?: string;
}

export interface ChapterProgress {
  id: string;
  chapterId: string;
  chapterTitle: string;
  orderIndex: number;
  progressPercentage: number;
  isCompleted: boolean;
  updatedAt: string;
  lessons: LearningProgress[];
}

export interface CourseProgress {
  enrollmentId: string;
  studentId: string;
  courseId: string;
  courseTitle: string;
  allowSeeking: boolean;
  progressPercentage: number;
  enrollmentStatus: EnrollmentStatus;
  enrolledAt: string;
  updatedAt: string;
  chapters: ChapterProgress[];
}

export interface CreateCourseRequest {
  title: string;
  description: string;
  thumbnailUrl?: string;
  level: CourseLevel;
  tags?: string[];
  isFree: boolean;
  price?: number;
  allowSeeking?: boolean;
}

export interface CreateChapterRequest {
  title: string;
  orderIndex: number;
}

export interface CreateLessonRequest {
  title: string;
  type: LessonType;
  videoUrl?: string;
  videoStatus?: VideoStatus;
  documentUrl?: string;
  duration?: number;
  quizQuestionCount?: number;
  orderIndex: number;
  isPreview?: boolean;
  allowSeeking?: boolean;
}

export interface QuizQuestion {
  id: string;
  questionText: string;
  difficulty: QuizDifficulty;
  type: QuizQuestionType;
  answerA: string;
  answerB: string;
  answerC: string;
  answerD: string;
  correctAnswers?: string;
}

export interface QuizQuestionRequest extends Omit<QuizQuestion, 'id' | 'correctAnswers'> {
  correctAnswers: string;
}

export interface QuizSubmissionResult {
  correctCount: number;
  incorrectCount: number;
  unansweredCount: number;
  totalQuestions: number;
  scorePercentage: number;
  elapsedSeconds: number;
  submittedAt: string;
}

export interface QuizAttempt {
  attemptId: string;
  startedAt: string;
  expiresAt: string;
  timeLimitSeconds: number;
  questions: QuizQuestion[];
}

export interface QuizAttemptHistory {
  attemptId: string;
  correctCount: number;
  incorrectCount: number;
  unansweredCount: number;
  totalQuestions: number;
  scorePercentage: number;
  elapsedSeconds: number;
  submittedAt: string;
}

export interface QuizAnswerSubmission {
  questionId: string;
  selectedAnswers: string[];
}
