import { ChangeDetectorRef, effect, inject } from '@angular/core';
import { AbstractControl } from '@angular/forms';
import { merge } from 'rxjs';

export function refreshOnControlEvents(controls: () => readonly AbstractControl[]): void {
  const changeDetector = inject(ChangeDetectorRef);

  effect((onCleanup) => {
    const subscription = merge(...controls().map((control) => control.events)).subscribe(() =>
      changeDetector.markForCheck(),
    );

    onCleanup(() => subscription.unsubscribe());
  });
}
