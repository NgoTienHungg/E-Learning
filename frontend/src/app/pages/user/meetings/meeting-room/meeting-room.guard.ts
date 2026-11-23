import { CanDeactivateFn } from '@angular/router';

interface ConfirmMeetingLeave {
  confirmNavigationAway(): Promise<boolean>;
}

export const canDeactivateMeetingRoom: CanDeactivateFn<ConfirmMeetingLeave> =
  component => component.confirmNavigationAway();
