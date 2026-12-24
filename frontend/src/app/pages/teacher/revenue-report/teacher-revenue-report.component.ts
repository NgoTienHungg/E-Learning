import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { CourseRevenueItem, PaymentService, RevenueReport } from '../../../core/payment.service';

@Component({
  selector: 'app-teacher-revenue-report',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './teacher-revenue-report.component.html',
  styleUrl: './teacher-revenue-report.component.css'
})
export class TeacherRevenueReportComponent {
  private readonly paymentService = inject(PaymentService);

  from = this.monthStart();
  to = this.today();
  courses: CourseRevenueItem[] = [];
  report: RevenueReport<CourseRevenueItem> | null = null;
  page = 0;
  readonly pageSize = 10;
  loading = false;
  exporting = false;
  hasRun = false;
  error = '';

  runReport(): void {
    if (!this.isDateRangeValid()) return;
    this.page = 0;
    this.loadReport();
  }

  changePage(page: number): void {
    if (page < 0 || page >= (this.report?.totalPages ?? 0) || page === this.page || this.loading) return;
    this.page = page;
    this.loadReport();
  }

  exportReport(): void {
    if (!this.isDateRangeValid() || !this.report) return;
    this.exporting = true;
    this.error = '';
    this.paymentService.getTeacherCourseRevenue(this.from, this.to, 0, 10000).subscribe({
      next: result => {
        const rows = [
          ['Khóa học', 'Mã khóa học', 'Số đơn thành công', 'Doanh thu (VND)'],
          ...result.items.map(course => [
            course.courseTitle,
            course.courseId,
            String(course.paidOrders),
            String(course.revenue)
          ])
        ];
        this.downloadCsv(rows, `doanh-thu-khoa-hoc-${this.from}-${this.to}.csv`);
        this.exporting = false;
      },
      error: () => {
        this.error = 'Không thể xuất báo cáo doanh thu.';
        this.exporting = false;
      }
    });
  }

  printReport(): void {
    if (!this.report) return;
    const oldTitle = document.title;
    document.title = `Bao-cao-doanh-thu-khoa-hoc-${this.from}-${this.to}`;
    window.print();
    document.title = oldTitle;
  }

  private loadReport(): void {
    this.loading = true;
    this.hasRun = true;
    this.error = '';
    this.report = null;
    this.courses = [];
    this.paymentService.getTeacherCourseRevenue(this.from, this.to, this.page, this.pageSize).subscribe({
      next: result => {
        this.report = result;
        this.courses = result.items;
        this.loading = false;
      },
      error: () => {
        this.error = 'Không thể tải báo cáo doanh thu. Vui lòng thử lại.';
        this.loading = false;
      }
    });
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
    return this.toDateInput(new Date());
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

  private downloadCsv(rows: string[][], filename: string): void {
    const csv = rows
      .map(row => row.map(value => `"${String(value ?? '').replace(/"/g, '""')}"`).join(','))
      .join('\r\n');
    const blob = new Blob(['\uFEFF', csv], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.click();
    URL.revokeObjectURL(url);
  }
}
