import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { CourseService } from '../../../core/course.service';
import { UserService } from '../../../core/user.service';
import { Course } from '../../../core/course.models';

@Component({
  selector: 'app-admin-dashboard',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './admin-dashboard.component.html',
  styleUrls: ['./admin-dashboard.component.css']
})
export class AdminDashboardComponent implements OnInit {
  private readonly courseService = inject(CourseService);
  private readonly userService = inject(UserService);

  courses: Course[] = [];
  totalCourses = 0;
  totalUsers = 0;
  loading = true;
  readonly eurekaDashboardUrl =
    typeof window !== 'undefined' &&
    window.location.hostname !== 'localhost' &&
    window.location.hostname !== '127.0.0.1'
      ? `${window.location.protocol}//eureka.${window.location.hostname}/`
      : 'http://localhost:8761/';

  ngOnInit(): void {
    this.loadAdminData();
  }

  loadAdminData(): void {
    this.loading = true;

    this.courseService.getAdminCourses(0, 10).subscribe({
      next: res => {
        this.courses = res.courses;
        this.totalCourses = res.totalItems;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      }
    });

    this.userService.getUsers(0, 1).subscribe({
      next: res => {
        this.totalUsers = res.totalItems;
      },
      error: () => undefined
    });
  }

  publishedCount(): number {
    return this.courses.filter(c => c.publishStatus === 'PUBLISHED').length;
  }
}
