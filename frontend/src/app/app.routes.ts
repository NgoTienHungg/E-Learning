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
import { CourseDetailComponent } from './pages/user/course-detail/course-detail.component';
import {
  canDeactivateLearningRoom,
  LearningRoomComponent
} from './pages/user/learning-room/learning-room.component';
import { MyCoursesComponent } from './pages/user/my-courses/my-courses.component';
import { PaymentResultComponent } from './pages/user/payment-result/payment-result.component';
import { AiAssistantPageComponent } from './pages/user/ai-assistant/ai-assistant-page.component';

import { UserRole } from './core/auth.service';

const authenticatedRoles: UserRole[] = ['ADMIN', 'USER', 'STUDENT', 'TEACHER'];

export const routes: Routes = [
  // Public & Authentication
  { path: 'login', component: LoginComponent },
  { path: 'admin/login', component: AdminLoginComponent },
  { path: 'auth/callback', component: GoogleCallbackComponent },
  { path: 'select-role', component: SelectRoleComponent, canActivate: [pendingRoleGuard] },

  // Admin & Management
  { path: 'admin/dashboard', component: AdminDashboardComponent, canActivate: [roleGuard(['ADMIN'])] },
  { path: 'admin/users', component: AdminUsersComponent, canActivate: [roleGuard(['ADMIN'])] },
  { path: 'teacher/dashboard', component: TeacherDashboardComponent, canActivate: [roleGuard(['TEACHER', 'ADMIN'])] },

  // Student & Course Experience
  { path: 'courses', component: CourseCatalogComponent, canActivate: [roleGuard(authenticatedRoles)] },
  { path: 'courses/:id', component: CourseDetailComponent, canActivate: [roleGuard(authenticatedRoles)] },
  {
    path: 'learn/:courseId',
    component: LearningRoomComponent,
    canActivate: [roleGuard(authenticatedRoles)],
    canDeactivate: [canDeactivateLearningRoom]
  },
  {
    path: 'learn/:courseId/lesson/:lessonId',
    component: LearningRoomComponent,
    canActivate: [roleGuard(authenticatedRoles)],
    canDeactivate: [canDeactivateLearningRoom]
  },
  { path: 'my-courses', component: MyCoursesComponent, canActivate: [roleGuard(authenticatedRoles)] },
  { path: 'ai-assistant', component: AiAssistantPageComponent, canActivate: [roleGuard(authenticatedRoles)] },
  { path: 'payment/result', component: PaymentResultComponent, canActivate: [roleGuard(authenticatedRoles)] },

  // Legacy & Fallback Redirects
  { path: 'user/courses', redirectTo: 'courses', pathMatch: 'full' },
  { path: '', pathMatch: 'full', redirectTo: 'login' },
  { path: '**', redirectTo: 'login' }
];