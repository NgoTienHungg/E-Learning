import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  standalone: true,
  templateUrl: './select-role.component.html',
  styleUrl: './select-role.component.css'
})
export class SelectRoleComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  selectedRole: 'USER' | 'TEACHER' | null = null;
  busy = false;
  error = '';

  confirmSelection(): void {
    if (!this.selectedRole || this.busy) return;

    this.busy = true;
    this.error = '';
    this.auth.setRole(this.selectedRole).subscribe({
      next: result => {
        this.auth.storeSession(result);
        void this.router.navigate([this.auth.getHomeRoute() ?? '/login']);
      },
      error: () => {
        this.error = 'Không thể lưu vai trò. Vui lòng đăng nhập lại.';
        this.busy = false;
      }
    });
  }
}