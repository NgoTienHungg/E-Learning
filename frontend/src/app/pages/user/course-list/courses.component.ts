import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { CourseService } from '../../../core/course.service';
import { Course, CourseLevel } from '../../../core/course.models';

@Component({
  selector: 'app-courses',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './courses.component.html',
  styleUrl: './courses.component.css'
})
export class CourseCatalogComponent implements OnInit {
  private readonly courseService = inject(CourseService);
  private readonly router = inject(Router);

  courses: Course[] = [];
  loading = true;
  error = '';
  searchQuery = '';
  selectedLevel: CourseLevel | 'ALL' = 'ALL';
  selectedPricing: 'ALL' | 'FREE' | 'PAID' = 'ALL';

  currentPage = 0;
  pageSize = 12;
  totalItems = 0;
  totalPages = 0;

  ngOnInit(): void {
    this.loadCourses();
  }

  loadCourses(): void {
    this.loading = true;
    this.error = '';

    this.courseService.getCourses(this.currentPage, this.pageSize, this.searchQuery).subscribe({
      next: res => {
        let list = res.courses;
        // Client-side filtering for Level & Pricing if specified
        if (this.selectedLevel !== 'ALL') {
          list = list.filter(c => c.level === this.selectedLevel);
        }
        if (this.selectedPricing === 'FREE') {
          list = list.filter(c => c.isFree);
        } else if (this.selectedPricing === 'PAID') {
          list = list.filter(c => !c.isFree);
        }

        this.courses = list;
        this.totalPages = res.totalPages;
        this.totalItems = res.totalItems;
        this.loading = false;
      },
      error: () => {
        this.error = 'Không thể tải danh sách khóa học. Vui lòng kiểm tra kết nối mạng và thử lại.';
        this.loading = false;
      }
    });
  }

  onSearch(): void {
    this.currentPage = 0;
    this.loadCourses();
  }

  filterLevel(level: CourseLevel | 'ALL'): void {
    this.selectedLevel = level;
    this.currentPage = 0;
    this.loadCourses();
  }

  filterPricing(pricing: 'ALL' | 'FREE' | 'PAID'): void {
    this.selectedPricing = pricing;
    this.currentPage = 0;
    this.loadCourses();
  }

  resetFilters(): void {
    this.searchQuery = '';
    this.selectedLevel = 'ALL';
    this.selectedPricing = 'ALL';
    this.currentPage = 0;
    this.loadCourses();
  }

  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages && page !== this.currentPage) {
      this.currentPage = page;
      this.loadCourses();
      window.scrollTo({ top: 0, behavior: 'smooth' });
    }
  }

  formatPrice(price: number): string {
    if (!price || price === 0) return 'Miễn phí';
    return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(price);
  }

  levelLabel(level: CourseLevel): string {
    switch (level) {
      case 'BEGINNER': return 'Cơ bản';
      case 'INTERMEDIATE': return 'Trung cấp';
      case 'ADVANCED': return 'Nâng cao';
      default: return level;
    }
  }
}
