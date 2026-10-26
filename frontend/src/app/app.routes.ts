import { Routes } from '@angular/router';
import { AdminLoginComponent } from './auth/admin-login/admin-login.component';
import { GoogleCallbackComponent } from './auth/callback/google-callback.component';
import { LoginComponent } from './auth/login/login.component';
import { SelectRoleComponent } from './auth/select-role/select-role.component';
import { pendingRoleGuard, roleGuard } from './core/auth.guard';
import { AdminDashboardComponent } from './pages/admin/dashboard/admin-dashboard.component';
import { AdminUsersComponent } from './pages/admin/users/admin-users.component';
import { TeacherDashboardComponent } from './pages/teacher/dashboard/teacher-dashboard.component';
import { CourseCatalogComponent } from './pages/user/course-list/courses.component';

export const routes: Routes = [
  { path: 'admin/login', component: AdminLoginComponent },
  { path: 'login', component: LoginComponent },
  { path: 'auth/callback', component: GoogleCallbackComponent },
  { path: 'select-role', component: SelectRoleComponent, canActivate: [pendingRoleGuard] },

  { path: 'admin/dashboard', component: AdminDashboardComponent, canActivate: [roleGuard(['ADMIN'])] },
  { path: 'admin/users', component: AdminUsersComponent, canActivate: [roleGuard(['ADMIN'])] },
  { path: 'teacher/dashboard', component: TeacherDashboardComponent, canActivate: [roleGuard(['TEACHER'])] },
  { path: 'user/courses', redirectTo: 'courses', pathMatch: 'full' },
  { path: 'payment/result', redirectTo: 'courses', pathMatch: 'full' },
  { path: 'courses', component: CourseCatalogComponent, canActivate: [roleGuard(['ADMIN', 'USER', 'STUDENT', 'TEACHER'])] },
  { path: '', pathMatch: 'full', redirectTo: 'login' },
  { path: '**', redirectTo: 'login' }
];