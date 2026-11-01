import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { CourseService } from '../../../core/course.service';
import { Enrollment } from '../../../core/course.models';

@Component({
  selector: 'app-my-courses',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './my-courses.component.html',
  styleUrl: './my-courses.component.css'
})
export class MyCoursesComponent implements OnInit {
  private readonly courseService = inject(CourseService);
  private readonly router = inject(Router);

  enrollments: Enrollment[] = [];
  loading = true;
  error = '';

  currentPage = 0;
  pageSize = 10;
  totalPages = 0;
  totalItems = 0;

  activeTab: 'ALL' | 'IN_PROGRESS' | 'COMPLETED' = 'ALL';

  ngOnInit(): void {
    this.loadEnrollments();
  }

  loadEnrollments(): void {
    this.loading = true;
    this.error = '';

    this.courseService.getMyEnrollments(this.currentPage, this.pageSize).subscribe({
      next: res => {
        this.enrollments = res.enrollments;
        this.totalPages = res.totalPages;
        this.totalItems = res.totalItems;
        this.loading = false;
      },
      error: () => {
        this.error = 'Không thể tải danh sách khóa học của bạn. Vui lòng thử lại.';
        this.loading = false;
      }
    });
  }

  filteredEnrollments(): Enrollment[] {
    if (this.activeTab === 'IN_PROGRESS') {
      return this.enrollments.filter(e => e.progressPercentage < 100);
    }
    if (this.activeTab === 'COMPLETED') {
      return this.enrollments.filter(e => e.progressPercentage >= 100);
    }
    return this.enrollments;
  }

  setTab(tab: 'ALL' | 'IN_PROGRESS' | 'COMPLETED'): void {
    this.activeTab = tab;
  }

  inProgressCount(): number {
    return this.enrollments.filter(e => e.progressPercentage < 100).length;
  }

  completedCount(): number {
    return this.enrollments.filter(e => e.progressPercentage >= 100).length;
  }
}
