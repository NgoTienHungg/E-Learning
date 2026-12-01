import { Component, inject } from '@angular/core';
import { CommonModule, DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Course, CourseLevel, PublishStatus } from '../../../core/course.models';
import { CoursePageResult, CourseService } from '../../../core/course.service';

@Component({
  selector: 'app-admin-courses',
  standalone: true,
  imports: [CommonModule, DatePipe, FormsModule, RouterLink],
  templateUrl: './admin-courses.component.html',
  styleUrl: './admin-courses.component.css'
})
export class AdminCoursesComponent {
  private readonly courseService = inject(CourseService);

  courses: Course[] = [];
  search = '';
  status: PublishStatus | '' = '';
  level: CourseLevel | '' = '';
  page = 0;
  readonly pageSize = 10;
  totalPages = 0;
  totalItems = 0;
  loading = true;
  error = '';

  constructor() {
    this.loadCourses();
  }

  loadCourses(): void {
    this.loading = true;
    this.error = '';
    this.courseService.getAdminCourses(this.page, this.pageSize, this.search, this.status, this.level).subscribe({
      next: (result: CoursePageResult) => {
        let items = result.courses;
        // Client-side fallback filtering when backend falls back to /api/v1/courses
        if (this.status) {
          items = items.filter(course => course.publishStatus === this.status);
        }
        if (this.level) {
          items = items.filter(course => course.level === this.level);
        }
        this.courses = items;
        this.totalPages = result.totalPages;
        this.totalItems = result.totalItems;
        this.loading = false;
      },
      error: () => {
        this.error = 'Không thể tải danh sách khóa học. Vui lòng thử lại.';
        this.loading = false;
      }
    });
  }

  applyFilters(): void {
    this.page = 0;
    this.loadCourses();
  }

  changePage(page: number): void {
    if (page < 0 || page >= this.totalPages || page === this.page || this.loading) return;
    this.page = page;
    this.loadCourses();
  }

  levelLabel(level: CourseLevel): string {
    switch (level) {
      case 'BEGINNER': return 'Cơ bản';
      case 'INTERMEDIATE': return 'Trung cấp';
      case 'ADVANCED': return 'Nâng cao';
      default: return level;
    }
  }

  statusLabel(status: PublishStatus): string {
    switch (status) {
      case 'PUBLISHED': return 'Đã xuất bản';
      case 'DRAFT': return 'Bản nháp';
      case 'ARCHIVED': return 'Lưu trữ';
      default: return status;
    }
  }
}
