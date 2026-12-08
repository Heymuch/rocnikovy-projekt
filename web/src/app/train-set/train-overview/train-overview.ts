import {
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal,
  ChangeDetectionStrategy
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { HttpErrorResponse } from '@angular/common/http';

import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { TrainTable } from 'src/app/train-set/train-table/train-table';
import { TrainsOverviewStore } from 'src/app/train-set/trains-overview.store';
import { TrainSetsService } from 'src/app/train-set/train-set.service';
import { AssembleTrainSetsResponseDTO } from 'src/app/train-set/train-set';
import { apiErrorKey, globalApiErrorKey } from 'src/app/commons/error/api-error';

import {
  MatPaginatorModule,
  PageEvent
} from '@angular/material/paginator';
import { MatButtonModule } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';

import { StateMessage } from 'src/app/commons/ui/state-message/state-message';
import { PaginatedTableDirective } from 'src/app/commons/directives/paginated-table.directive';

/** Kolik kódů nových souprav vypsat ve snackbaru, zbytek se zkrátí na „…“. */
const MAX_CODES_IN_MESSAGE = 3;

@Component({
  selector: 'app-train-overview',
  imports: [
    TrainTable,
    TranslatePipe,
    MatPaginatorModule,
    MatButtonModule,
    MatIcon,
    MatProgressSpinner,
    PaginatedTableDirective,
    StateMessage,
  ],
  templateUrl: './train-overview.html',
  styleUrl: './train-overview.scss',
  changeDetection: ChangeDetectionStrategy.Eager,
})
export class TrainOverview implements OnInit {

  readonly store = inject(TrainsOverviewStore);
  readonly trains = this.store.trains;

  private readonly trainSetsService = inject(TrainSetsService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  /** Probíhá ruční sestavení vlaků – tlačítko je zablokované, aby nešlo spustit dvakrát. */
  readonly isAssembling = signal(false);

  ngOnInit(): void {
    this.store.loadTrains({
      pageNumber: this.store.page(),
      pageSize: this.store.size()
    });
  }

  onPageChange(event: PageEvent): void {
    this.store.changePage(
      event.pageIndex,
      event.pageSize
    );
  }

  /** Spustí POST /train-sets/assemble, ukáže souhrn a znovu načte seznam. */
  assembleTrains(): void {
    if (this.isAssembling()) return;

    this.isAssembling.set(true);

    this.trainSetsService.assembleTrainSets()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.isAssembling.set(false);
          this.showMessage(this.buildSummary(result), 8000);

          // Nadcházející vlaky jsou řazené podle odjezdu, nové soupravy
          // proto budou na začátku – načteme první stránku.
          this.store.loadTrains({
            pageNumber: 0,
            pageSize: this.store.size()
          });
        },
        error: (error: HttpErrorResponse) => {
          console.error('Failed to assemble train sets', error);
          this.isAssembling.set(false);

          // 401, zablokovaný účet a 5xx už ohlásil apiErrorInterceptor.
          if (globalApiErrorKey(error)) return;

          this.showMessage(
            this.translate.instant(
              apiErrorKey(error, 'train.overview.assemble.failed', {
                403: 'train.overview.assemble.forbidden',
              })
            ),
            5000
          );
        },
      });
  }

  private buildSummary(result: AssembleTrainSetsResponseDTO): string {
    if (result.createdTrainSetsCount === 0) {
      return this.translate.instant('train.overview.assemble.nothing');
    }

    const codes = result.createdTrainSetCodes;
    const shownCodes = codes.slice(0, MAX_CODES_IN_MESSAGE).join(', ')
      + (codes.length > MAX_CODES_IN_MESSAGE ? ', …' : '');

    return this.translate.instant('train.overview.assemble.success', {
      trains: result.createdTrainSetsCount,
      orders: result.assignedOrdersCount,
      codes: shownCodes,
    });
  }

  private showMessage(message: string, duration: number): void {
    this.snackBar.open(
      message,
      this.translate.instant('train.overview.assemble.close'),
      { duration }
    );
  }
}
