import { Routes } from '@angular/router';
import { AdminLoginComponent } from './auth/admin-login/admin-login.component';
import { GoogleCallbackComponent } from './auth/callback/google-callback.component';
import { LoginComponent } from './auth/login/login.component';
import { SelectRoleComponent } from './auth/select-role/select-role.component';
import { homeGuard, pendingRoleGuard, roleGuard } from './core/auth.guard';
import { AdminDashboardComponent } from './pages/admin/admin-dashboard.component';
import { AdminUsersComponent } from './pages/admin/admin-users.component';
import { TeacherDashboardComponent } from './pages/teacher/teacher-dashboard.component';
import { CoursesComponent } from './pages/user/courses.component';

export const routes: Routes = [
  { path: 'admin/login', component: AdminLoginComponent },
  { path: 'login', component: LoginComponent },
  { path: 'auth/callback', component: GoogleCallbackComponent },
  { path: 'select-role', component: SelectRoleComponent, canActivate: [pendingRoleGuard] },

  { path: 'admin/dashboard', component: AdminDashboardComponent, canActivate: [roleGuard(['ADMIN'])] },
  { path: 'admin/users', component: AdminUsersComponent, canActivate: [roleGuard(['ADMIN'])] },
  { path: 'teacher/dashboard', component: TeacherDashboardComponent, canActivate: [roleGuard(['TEACHER'])] },
  { path: 'user/courses', component: CoursesComponent, canActivate: [roleGuard(['STUDENT', 'USER'])] },
  { path: 'courses', pathMatch: 'full', component: CoursesComponent, canActivate: [homeGuard] },

  { path: '', pathMatch: 'full', component: CoursesComponent, canActivate: [homeGuard] },
  { path: '**', redirectTo: 'login' }
];