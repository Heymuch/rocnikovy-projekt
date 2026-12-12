import { ChangeDetectorRef, effect, inject } from '@angular/core';
import { AbstractControl } from '@angular/forms';
import { merge } from 'rxjs';

/**
 * Znovu vykreslí `OnPush` komponentu při každé změně stavu daných kontrolek
 * (hodnota, validita, touched, pristine).
 *
 * Změny zvenku, např. `patchValue` nebo `markAllAsTouched` v nadřazeném formuláři,
 * jinak komponentu neoznačí ke kontrole a chybové hlášky by se neukázaly.
 * Volá se v konstruktoru komponenty.
 */
export function refreshOnControlEvents(controls: () => readonly AbstractControl[]): void {
  const changeDetector = inject(ChangeDetectorRef);

  effect((onCleanup) => {
    const subscription = merge(...controls().map((control) => control.events)).subscribe(() =>
      changeDetector.markForCheck(),
    );

    onCleanup(() => subscription.unsubscribe());
  });
}
