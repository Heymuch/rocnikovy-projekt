import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { MatIcon } from '@angular/material/icon';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { TranslatePipe } from '@ngx-translate/core';

export type ViewState = 'loading' | 'error' | 'empty';

const DEFAULT_MESSAGES: Record<ViewState, string> = {
  loading: 'common.state.loading',
  error: 'common.state.loadError',
  empty: 'common.state.noData',
};

/**
 * Jednotné zobrazení stavu načítání / chyby / prázdných dat.
 * Případné akce (např. tlačítko Zpět) se vkládají jako obsah.
 */
@Component({
  selector: 'app-state-message',
  imports: [MatIcon, MatProgressSpinner, TranslatePipe],
  templateUrl: './state-message.html',
  styleUrl: './state-message.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '[attr.role]': "state() === 'error' ? 'alert' : 'status'",
    '[attr.data-state]': 'state()',
  },
})
export class StateMessage {
  readonly state = input.required<ViewState>();
  /** Volitelný vlastní překladový klíč. */
  readonly message = input<string>();

  protected readonly messageKey = computed(() => this.message() ?? DEFAULT_MESSAGES[this.state()]);
}
