import { HttpClient, HttpErrorResponse, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, map, throwError } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  Chapter,
  Course,
  CourseCurriculum,
  CourseProgress,
  CourseReview,
  CreateChapterRequest,
  CreateCourseRequest,
  CreateLessonRequest,
  Enrollment,
  Lesson,
  QuizAnswerSubmission,
  QuizQuestion,
  QuizQuestionRequest,
  QuizAttempt,
  QuizAttemptHistory,
  QuizSubmissionResult,
  PublishStatus
} from './course.models';

interface ApiResponse<T> {
  code?: number;
  message?: string;
  data: T;
  metadata?: {
    currentPage: number;
    pageSize: number;
    totalItems: number;
    totalPages: number;
  };
}

interface SpringPage<T> {
  content: T[];
  number: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CoursePageResult {
  courses: Course[];
  currentPage: number;
  pageSize: number;
  totalItems: number;
  totalPages: number;
}

export interface EnrollmentPageResult {
  enrollments: Enrollment[];
  currentPage: number;
  pageSize: number;
  totalItems: number;
  totalPages: number;
}

@Injectable({ providedIn: 'root' })
export class CourseService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = environment.apiGatewayUrl;

  private authHeaders(): HttpHeaders {
    const token = localStorage.getItem('accessToken');
    return new HttpHeaders(token ? { Authorization: `Bearer ${token}` } : {});
  }

  // --- Course Discovery & Details (Public / Student: chỉ lấy PUBLISHED) ---
  getCourses(page = 0, size = 12, search = ''): Observable<CoursePageResult> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (search.trim()) {
      params = params.set('search', search.trim());
    }

    return this.http.get<ApiResponse<Course[]>>(`${this.apiUrl}/api/v1/courses`, {
      headers: this.authHeaders(),
      params
    }).pipe(
      map(res => ({
        courses: res.data || [],
        currentPage: res.metadata?.currentPage ?? page + 1,
        pageSize: res.metadata?.pageSize ?? size,
        totalItems: res.metadata?.totalItems ?? (res.data ? res.data.length : 0),
        totalPages: res.metadata?.totalPages ?? 1
      }))
    );
  }

  // --- Teacher Courses (Lấy danh sách khóa học của chính giáo viên: DRAFT, PUBLISHED, ARCHIVED) ---
  getTeacherCourses(
    page = 0,
    size = 50,
    search = '',
    status = '',
    level = '',
    isFree: boolean | '' = ''
  ): Observable<CoursePageResult> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (search.trim()) {
      params = params.set('search', search.trim());
    }
    if (status) params = params.set('status', status);
    if (level) params = params.set('level', level);
    if (isFree !== '') params = params.set('isFree', isFree);

    return this.http.get<ApiResponse<Course[]>>(`${this.apiUrl}/api/v1/courses/teacher/my-courses`, {
      headers: this.authHeaders(),
      params
    }).pipe(
      map(res => ({
        courses: res.data || [],
        currentPage: res.metadata?.currentPage ?? page + 1,
        pageSize: res.metadata?.pageSize ?? size,
        totalItems: res.metadata?.totalItems ?? (res.data ? res.data.length : 0),
        totalPages: res.metadata?.totalPages ?? 1
      }))
    );
  }

  // --- Admin Courses (Lấy tất cả khóa học trong hệ thống cho Admin) ---
  getAdminCourses(
    page = 0,
    size = 10,
    search = '',
    status = '',
    level = ''
  ): Observable<CoursePageResult> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (search.trim()) {
      params = params.set('search', search.trim());
    }
    if (status) {
      params = params.set('status', status);
    }
    if (level) {
      params = params.set('level', level);
    }

    return this.http.get<ApiResponse<Course[]>>(`${this.apiUrl}/api/v1/courses/admin`, {
      headers: this.authHeaders(),
      params
    }).pipe(
      map(res => ({
        courses: res.data || [],
        currentPage: res.metadata?.currentPage ?? page + 1,
        pageSize: res.metadata?.pageSize ?? size,
        totalItems: res.metadata?.totalItems ?? (res.data ? res.data.length : 0),
        totalPages: res.metadata?.totalPages ?? 1
      })),
      catchError((err: HttpErrorResponse) => {
        if (err.status === 404) {
          return this.getCourses(page, size, search);
        }
        return throwError(() => err);
      })
    );
  }

  getAdminCourseById(id: string): Observable<Course> {
    return this.http.get<ApiResponse<Course>>(`${this.apiUrl}/api/v1/courses/admin/${id}`, {
      headers: this.authHeaders()
    }).pipe(
      map(res => res.data),
      catchError((err: HttpErrorResponse) => {
        if (err.status === 404 || err.status === 403) {
          return this.getCourseById(id);
        }
        return throwError(() => err);
      })
    );
  }

  getCourseById(id: string): Observable<Course> {
    return this.http.get<ApiResponse<Course>>(`${this.apiUrl}/api/v1/courses/${id}`, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  getCurriculum(courseId: string): Observable<CourseCurriculum> {
    return this.http.get<ApiResponse<CourseCurriculum>>(`${this.apiUrl}/api/v1/courses/${courseId}/curriculum`, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  getLessonById(lessonId: string): Observable<Lesson> {
    return this.http.get<ApiResponse<Lesson>>(`${this.apiUrl}/api/v1/lessons/${lessonId}`, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  // --- Reviews ---
  getReviews(courseId: string, page = 0, size = 10): Observable<CourseReview[]> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ApiResponse<CourseReview[]>>(`${this.apiUrl}/api/v1/courses/${courseId}/reviews`, {
      headers: this.authHeaders(),
      params
    }).pipe(map(res => res.data || []));
  }

  createReview(courseId: string, rating: number, comment: string): Observable<CourseReview> {
    return this.http.post<ApiResponse<CourseReview>>(`${this.apiUrl}/api/v1/courses/${courseId}/reviews`, 
      { rating, comment }, 
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }

  // --- Enrollment & Learning Progress ---
  enrollCourse(courseId: string): Observable<Enrollment> {
    return this.http.post<ApiResponse<Enrollment>>(`${this.apiUrl}/api/v1/enrollments`, 
      { courseId }, 
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }

  getMyEnrollments(page = 0, size = 10): Observable<EnrollmentPageResult> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ApiResponse<any>>(`${this.apiUrl}/api/v1/enrollments/my-courses`, {
      headers: this.authHeaders(),
      params
    }).pipe(
      map(res => {
        const raw = res.data;
        if (raw && Array.isArray(raw.content)) {
          return {
            enrollments: raw.content as Enrollment[],
            currentPage: raw.number != null ? raw.number + 1 : page + 1,
            pageSize: raw.size ?? size,
            totalItems: raw.totalElements ?? raw.content.length,
            totalPages: raw.totalPages ?? 1
          };
        }
        if (Array.isArray(raw)) {
          return {
            enrollments: raw as Enrollment[],
            currentPage: res.metadata?.currentPage ?? page + 1,
            pageSize: res.metadata?.pageSize ?? size,
            totalItems: res.metadata?.totalItems ?? raw.length,
            totalPages: res.metadata?.totalPages ?? 1
          };
        }
        return {
          enrollments: [],
          currentPage: 1,
          pageSize: size,
          totalItems: 0,
          totalPages: 1
        };
      })
    );
  }

  getCourseEnrollments(courseId: string, page = 0, size = 50): Observable<EnrollmentPageResult> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ApiResponse<SpringPage<Enrollment>>>(
      `${this.apiUrl}/api/v1/enrollments/courses/${courseId}/students`,
      { headers: this.authHeaders(), params }
    ).pipe(map(response => ({
      enrollments: response.data.content,
      currentPage: response.data.number + 1,
      pageSize: response.data.size,
      totalItems: response.data.totalElements,
      totalPages: response.data.totalPages
    })));
  }

  getCourseProgress(courseId: string): Observable<CourseProgress> {
    return this.http.get<ApiResponse<CourseProgress>>(`${this.apiUrl}/api/v1/enrollments/courses/${courseId}/progress`, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  completeLesson(lessonId: string): Observable<CourseProgress> {
    return this.http.post<ApiResponse<CourseProgress>>(`${this.apiUrl}/api/v1/enrollments/lessons/${lessonId}/complete`, {}, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  // --- Course Management (Teacher / Admin) ---
  createCourse(payload: CreateCourseRequest): Observable<Course> {
    return this.http.post<ApiResponse<Course>>(`${this.apiUrl}/api/v1/courses`, payload, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  updateCourse(id: string, payload: Partial<CreateCourseRequest>): Observable<Course> {
    return this.http.put<ApiResponse<Course>>(`${this.apiUrl}/api/v1/courses/${id}`, payload, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  publishCourse(id: string, status: PublishStatus): Observable<Course> {
    return this.http.patch<ApiResponse<Course>>(`${this.apiUrl}/api/v1/courses/${id}/publish`, { status }, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  deleteCourse(id: string): Observable<void> {
    return this.http.delete<ApiResponse<void>>(`${this.apiUrl}/api/v1/courses/${id}`, {
      headers: this.authHeaders()
    }).pipe(map(() => undefined));
  }

  // --- Chapter Management ---
  createChapter(courseId: string, payload: CreateChapterRequest): Observable<Chapter> {
    return this.http.post<ApiResponse<Chapter>>(`${this.apiUrl}/api/v1/courses/${courseId}/chapters`, payload, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  updateChapter(chapterId: string, payload: { title: string }): Observable<Chapter> {
    return this.http.put<ApiResponse<Chapter>>(`${this.apiUrl}/api/v1/chapters/${chapterId}`, payload, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  reorderChapter(chapterId: string, newOrderIndex: number): Observable<Chapter> {
    return this.http.patch<ApiResponse<Chapter>>(`${this.apiUrl}/api/v1/chapters/${chapterId}/reorder`, 
      { newOrderIndex }, 
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }

  deleteChapter(chapterId: string): Observable<void> {
    return this.http.delete<ApiResponse<void>>(`${this.apiUrl}/api/v1/chapters/${chapterId}`, {
      headers: this.authHeaders()
    }).pipe(map(() => undefined));
  }

  // --- Lesson Management ---
  createLesson(chapterId: string, payload: CreateLessonRequest): Observable<Lesson> {
    return this.http.post<ApiResponse<Lesson>>(`${this.apiUrl}/api/v1/chapters/${chapterId}/lessons`, payload, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  updateLesson(lessonId: string, payload: Partial<CreateLessonRequest>): Observable<Lesson> {
    return this.http.put<ApiResponse<Lesson>>(`${this.apiUrl}/api/v1/lessons/${lessonId}`, payload, {
      headers: this.authHeaders()
    }).pipe(map(res => res.data));
  }

  reorderLesson(lessonId: string, newOrderIndex: number): Observable<Lesson> {
    return this.http.patch<ApiResponse<Lesson>>(`${this.apiUrl}/api/v1/lessons/${lessonId}/reorder`, 
      { newOrderIndex }, 
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }

  deleteLesson(lessonId: string): Observable<void> {
    return this.http.delete<ApiResponse<void>>(`${this.apiUrl}/api/v1/lessons/${lessonId}`, {
      headers: this.authHeaders()
    }).pipe(map(() => undefined));
  }

  // --- Quiz Management ---
  getQuizQuestions(lessonId: string): Observable<QuizQuestion[]> {
    return this.http.get<ApiResponse<QuizQuestion[]>>(
      `${this.apiUrl}/api/v1/lessons/${lessonId}/quiz/questions`,
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data || []));
  }

  createQuizQuestion(lessonId: string, payload: QuizQuestionRequest): Observable<QuizQuestion> {
    return this.http.post<ApiResponse<QuizQuestion>>(
      `${this.apiUrl}/api/v1/lessons/${lessonId}/quiz/questions`, payload,
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }

  updateQuizQuestion(
    lessonId: string, questionId: string, payload: QuizQuestionRequest
  ): Observable<QuizQuestion> {
    return this.http.put<ApiResponse<QuizQuestion>>(
      `${this.apiUrl}/api/v1/lessons/${lessonId}/quiz/questions/${questionId}`, payload,
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }

  deleteQuizQuestion(lessonId: string, questionId: string): Observable<void> {
    return this.http.delete<ApiResponse<void>>(
      `${this.apiUrl}/api/v1/lessons/${lessonId}/quiz/questions/${questionId}`,
      { headers: this.authHeaders() }
    ).pipe(map(() => undefined));
  }

  deleteAllQuizQuestions(lessonId: string): Observable<void> {
    return this.http.delete<ApiResponse<void>>(
      `${this.apiUrl}/api/v1/lessons/${lessonId}/quiz/questions`,
      { headers: this.authHeaders() }
    ).pipe(map(() => undefined));
  }

  downloadQuizTemplate(lessonId: string): Observable<Blob> {
    return this.http.get(`${this.apiUrl}/api/v1/lessons/${lessonId}/quiz/template`, {
      headers: this.authHeaders(),
      responseType: 'blob'
    });
  }

  importQuizQuestions(lessonId: string, file: File): Observable<QuizQuestion[]> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<ApiResponse<QuizQuestion[]>>(
      `${this.apiUrl}/api/v1/lessons/${lessonId}/quiz/import`, formData,
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data || []));
  }

  startStudentQuiz(lessonId: string): Observable<QuizAttempt> {
    return this.http.post<ApiResponse<QuizAttempt>>(
      `${this.apiUrl}/api/v1/enrollments/lessons/${lessonId}/quiz/attempts`, {},
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }

  getStudentQuizHistory(lessonId: string): Observable<QuizAttemptHistory[]> {
    return this.http.get<ApiResponse<QuizAttemptHistory[]>>(
      `${this.apiUrl}/api/v1/enrollments/lessons/${lessonId}/quiz/history`,
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data || []));
  }

  submitQuiz(
    lessonId: string, attemptId: string, answers: QuizAnswerSubmission[]
  ): Observable<QuizSubmissionResult> {
    return this.http.post<ApiResponse<QuizSubmissionResult>>(
      `${this.apiUrl}/api/v1/enrollments/lessons/${lessonId}/quiz/submit`, { attemptId, answers },
      { headers: this.authHeaders() }
    ).pipe(map(res => res.data));
  }
}
