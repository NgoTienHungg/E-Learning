import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  CourseRevenueItem,
  PaymentService,
  RevenueReport,
  TeacherRevenueItem
} from '../../../core/payment.service';

@Component({
  selector: 'app-admin-revenue-report',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './admin-revenue-report.component.html',
  styleUrl: './admin-revenue-report.component.css'
})
export class AdminRevenueReportComponent {
  private readonly paymentService = inject(PaymentService);

  from = this.monthStart();
  to = this.today();
  teachers: TeacherRevenueItem[] = [];
  courses: CourseRevenueItem[] = [];
  report: RevenueReport<TeacherRevenueItem | CourseRevenueItem> | null = null;
  selectedTeacher: TeacherRevenueItem | null = null;
  page = 0;
  readonly pageSize = 10;
  loading = false;
  hasRun = false;
  error = '';

  runReport(): void {
    if (!this.isDateRangeValid()) return;
    this.selectedTeacher = null;
    this.page = 0;
    this.loadTeachers();
  }

  openTeacher(teacher: TeacherRevenueItem): void {
    this.selectedTeacher = teacher;
    this.page = 0;
    this.loadCourses();
  }

  backToTeachers(): void {
    this.selectedTeacher = null;
    this.loadTeachers();
  }

  changePage(page: number): void {
    const totalPages = this.report?.totalPages ?? 0;
    if (page < 0 || page >= totalPages || page === this.page || this.loading) return;
    this.page = page;
    if (this.selectedTeacher) this.loadCourses();
    else this.loadTeachers();
  }

  private loadTeachers(): void {
    this.loading = true;
    this.hasRun = true;
    this.error = '';
    this.report = null;
    this.teachers = [];
    this.courses = [];
    this.paymentService.getAdminTeacherRevenue(this.from, this.to, this.page, this.pageSize).subscribe({
      next: result => {
        this.report = result;
        this.teachers = result.items;
        this.courses = [];
        this.loading = false;
      },
      error: () => this.fail('Không thể tải báo cáo doanh thu giảng viên. Vui lòng thử lại.')
    });
  }

  private loadCourses(): void {
    if (!this.selectedTeacher) return;
    this.loading = true;
    this.hasRun = true;
    this.error = '';
    this.report = null;
    this.courses = [];
    this.paymentService.getAdminTeacherCourseRevenue(
      this.selectedTeacher.teacherId, this.from, this.to, this.page, this.pageSize
    ).subscribe({
      next: result => {
        this.report = result;
        this.courses = result.items;
        this.loading = false;
      },
      error: () => this.fail('Không thể tải doanh thu khóa học. Vui lòng thử lại.')
    });
  }

  private fail(message: string): void {
    this.error = message;
    this.loading = false;
  }

  private isDateRangeValid(): boolean {
    this.error = '';
    if (!this.from || !this.to || this.from > this.to) {
      this.error = 'Vui lòng chọn khoảng thời gian hợp lệ (từ ngày không sau đến ngày).';
      return false;
    }
    return true;
  }

  private today(): string {
    const today = new Date();
    return this.toDateInput(today);
  }

  private monthStart(): string {
    const today = new Date();
    return this.toDateInput(new Date(today.getFullYear(), today.getMonth(), 1));
  }

  private toDateInput(date: Date): string {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
  }
}
