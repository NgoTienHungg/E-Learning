import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { UserProfile, UserService } from '../../core/user.service';

@Component({
  selector: 'app-admin-users',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './admin-users.component.html',
  styleUrls: ['./admin-users.component.css']
})
export class AdminUsersComponent implements OnInit {
  private readonly userService = inject(UserService);

  users: UserProfile[] = [];
  loading = false;
  error = '';

  ngOnInit(): void {
    this.loadUsers();
  }

  loadUsers(): void {
    this.loading = true;
    this.error = '';
    this.userService.getAllUsers().subscribe({
      next: (users: UserProfile[]) => {
        this.users = users ?? [];
        this.loading = false;
      },
      error: () => {
        this.error = 'Không thể tải danh sách người dùng. Vui lòng thử lại sau.';
        this.loading = false;
      }
    });
  }
}
