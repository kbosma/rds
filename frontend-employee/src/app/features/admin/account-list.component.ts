import { Component, DestroyRef, inject, OnInit, signal, ViewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatTableModule, MatTableDataSource } from '@angular/material/table';
import { MatPaginatorModule, MatPaginator } from '@angular/material/paginator';
import { MatSortModule, MatSort } from '@angular/material/sort';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ConfirmService } from '../../shared/services/confirm.service';
import { Router } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { AccountService } from './account.service';
import { PersonService } from './person.service';
import { OrganizationService } from './organization.service';
import { AccountRoleService } from './account-role.service';
import { AuthService } from '../../core/auth/auth.service';
import { RowActionsComponent } from '../../shared/components/row-actions.component';
import { Account } from '../../shared/models';
import { EmptyStateComponent } from '../../shared/components/empty-state.component';

interface AccountRow extends Account {
  personName: string;
  organizationName: string;
  organizationId: string;
  roleDescriptions: string[];
}

interface FilterChip {
  labelKey?: string;
  label?: string;
  value: string;
}

@Component({
  selector: 'app-account-list',
  standalone: true,
  imports: [
    EmptyStateComponent,
    MatTableModule,
    MatPaginatorModule,
    MatSortModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatIconModule,
    MatProgressSpinnerModule,
    MatSnackBarModule,
    RowActionsComponent,
    TranslatePipe,
  ],
  template: `
    <div class="page-header">
      <h1>{{ 'accounts.title' | translate }}</h1>
      <button mat-raised-button color="primary" (click)="navigateToNew()">
        <mat-icon>add</mat-icon> {{ 'accounts.newAccount' | translate }}
      </button>
    </div>

    <div class="filter-bar">
      <mat-form-field appearance="outline" class="search-field">
        <mat-label>{{ 'common.search' | translate }}</mat-label>
        <mat-icon matPrefix>search</mat-icon>
        <input matInput (keyup)="applyFilter($event)" [placeholder]="'accounts.searchPlaceholder' | translate" />
      </mat-form-field>

      <mat-button-toggle-group class="filter-toggles" [value]="activeRoleChip()" (change)="filterByRole($event.value)"
                               [attr.aria-label]="'accounts.filterRole' | translate" hideSingleSelectionIndicator>
        @for (chip of roleChips(); track chip.value) {
          <mat-button-toggle [value]="chip.value">{{ chip.labelKey ? (chip.labelKey | translate) : chip.label }}</mat-button-toggle>
        }
      </mat-button-toggle-group>

      @if (canSeeOrganizations) {
        <mat-button-toggle-group class="filter-toggles" [value]="activeOrgChip()" (change)="filterByOrganization($event.value)"
                                 [attr.aria-label]="'accounts.filterOrganization' | translate" hideSingleSelectionIndicator>
          @for (chip of orgChips(); track chip.value) {
            <mat-button-toggle [value]="chip.value">{{ chip.labelKey ? (chip.labelKey | translate) : chip.label }}</mat-button-toggle>
          }
        </mat-button-toggle-group>
      }
    </div>

    @if (loading()) {
      <div class="loading">
        <mat-spinner diameter="40"></mat-spinner>
      </div>
    } @else {
      <div class="table-container">
        <table mat-table [dataSource]="dataSource" matSort class="full-width">
          <ng-container matColumnDef="userName">
            <th mat-header-cell *matHeaderCellDef mat-sort-header>{{ 'accounts.username' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="cell-nowrap">{{ row.userName }}</td>
          </ng-container>

          <ng-container matColumnDef="person">
            <th mat-header-cell *matHeaderCellDef mat-sort-header>{{ 'accounts.person' | translate }}</th>
            <td mat-cell *matCellDef="let row">{{ row.personName }}</td>
          </ng-container>

          <ng-container matColumnDef="organization">
            <th mat-header-cell *matHeaderCellDef mat-sort-header>{{ 'accounts.organization' | translate }}</th>
            <td mat-cell *matCellDef="let row">{{ row.organizationName }}</td>
          </ng-container>

          <ng-container matColumnDef="status">
            <th mat-header-cell *matHeaderCellDef>{{ 'common.status' | translate }}</th>
            <td mat-cell *matCellDef="let row">
              <span class="badge status-badge" [class.badge-success]="!row.locked" [class.badge-danger]="row.locked">
                {{ row.locked ? ('accounts.locked' | translate) : ('accounts.active' | translate) }}
              </span>
            </td>
          </ng-container>

          <ng-container matColumnDef="actions" stickyEnd>
            <th mat-header-cell *matHeaderCellDef class="actions-header">{{ 'common.actions' | translate }}</th>
            <td mat-cell *matCellDef="let row" class="actions-cell">
              <app-row-actions [canView]="canView" [canEdit]="canEdit" [canDelete]="canDelete"
                               (view)="viewAccount(row)" (edit)="navigateToEdit(row)" (remove)="deleteAccount(row)" />
            </td>
          </ng-container>

          <tr mat-header-row *matHeaderRowDef="displayedColumns"></tr>
          <tr mat-row *matRowDef="let row; columns: displayedColumns"></tr>

          <tr class="mat-row" *matNoDataRow>
            <td class="mat-cell no-data" [attr.colspan]="displayedColumns.length">
              <app-empty-state icon="manage_accounts" [filtered]="dataSource.data.length > 0" [message]="'accounts.emptyState' | translate">
                <button mat-stroked-button class="act-create" (click)="navigateToNew()"><mat-icon>add</mat-icon> {{ 'accounts.newAccount' | translate }}</button>
              </app-empty-state>
            </td>
          </tr>
        </table>
      </div>

      <mat-paginator [pageSizeOptions]="[10, 25, 50]" showFirstLastButtons></mat-paginator>
    }

    <div class="legend">
      <span class="legend-item"><span class="badge badge-success">{{ 'accounts.active' | translate }}</span> {{ 'accounts.legendActive' | translate }}</span>
      <span class="legend-item"><span class="badge badge-danger">{{ 'accounts.locked' | translate }}</span> {{ 'accounts.legendLocked' | translate }}</span>
    </div>
  `,
  styles: [`
    .filter-toggles { flex-wrap: wrap; align-self: center; }
    .legend {
      display: flex;
      gap: 24px;
      margin-top: 16px;
      font-size: 13px;
      color: var(--ui-text-muted);
    }
    .legend-item {
      display: flex;
      align-items: center;
      gap: 8px;
    }
  `],
})
export class AccountListComponent implements OnInit {
  private accountService = inject(AccountService);
  private personService = inject(PersonService);
  private organizationService = inject(OrganizationService);
  private accountRoleService = inject(AccountRoleService);
  private authService = inject(AuthService);
  private destroyRef = inject(DestroyRef);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private translate = inject(TranslateService);
  private confirmService = inject(ConfirmService);

  canView = this.authService.hasAuthority('ACCOUNT_READ');
  canEdit = this.authService.hasAuthority('ACCOUNT_UPDATE');
  canDelete = this.authService.hasAuthority('ACCOUNT_DELETE');
  /** Organisaties tonen/kiezen: alleen wie ze mag zien (ORGANIZATION_READ), niet op basis van een rol. */
  canSeeOrganizations = this.authService.hasAuthority('ORGANIZATION_READ');
  displayedColumns = this.canSeeOrganizations
    ? ['userName', 'person', 'organization', 'status', 'actions']
    : ['userName', 'person', 'status', 'actions'];
  dataSource = new MatTableDataSource<AccountRow>();
  loading = signal(true);
  activeRoleChip = signal('ALL');
  activeOrgChip = signal('ALL');
  orgChips = signal<FilterChip[]>([{ labelKey: 'accounts.allOrganizations', value: 'ALL' }]);

  /** "Alle" plus de rollen die in de lijst voorkomen: geen vaste rolnamen, dus ook eigen rollen van een organisatie. */
  roleChips = signal<{ labelKey?: string; label?: string; value: string }[]>([{ labelKey: 'accounts.all', value: 'ALL' }]);

  @ViewChild(MatPaginator) paginator!: MatPaginator;
  @ViewChild(MatSort) sort!: MatSort;

  private allAccounts: AccountRow[] = [];

  ngOnInit() {
    forkJoin({
      accounts: this.accountService.getAll(),
      persons: this.personService.getAll(),
      organizations: this.canSeeOrganizations ? this.organizationService.getAll() : of([]),
      accountRoles: this.accountRoleService.getAll(),
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ accounts, persons, organizations, accountRoles }) => {
        const personMap = new Map(persons.map(p => [p.persoonId, p]));
        const orgMap = new Map(organizations.map(o => [o.organizationId, o.name]));
        const roleMap = new Map<string, string[]>();
        for (const ar of accountRoles) {
          const existing = roleMap.get(ar.account.accountId) || [];
          existing.push(ar.role.description);
          roleMap.set(ar.account.accountId, existing);
        }

        if (this.canSeeOrganizations) {
          this.orgChips.set([
            { labelKey: 'accounts.allOrganizations', value: 'ALL' },
            ...organizations.map(o => ({ label: o.name, value: o.organizationId })),
          ]);
        }

        this.allAccounts = accounts.map(a => {
          const person = personMap.get(a.personId);
          const orgId = person?.tenantOrganization || '';
          const personName = person
            ? `${person.firstname} ${person.prefix ? person.prefix + ' ' : ''}${person.lastname}`
            : a.personId;
          return {
            ...a,
            personName,
            organizationId: orgId,
            organizationName: orgMap.get(orgId) || '',
            roleDescriptions: roleMap.get(a.accountId) || [],
          };
        });

        this.dataSource.data = this.allAccounts;
        const roleNames = [...new Set(this.allAccounts.flatMap((a) => a.roleDescriptions))].sort((x, y) => x.localeCompare(y));
        this.roleChips.set([{ labelKey: 'accounts.all', value: 'ALL' }, ...roleNames.map((name) => ({ label: name, value: name }))]);
        this.loading.set(false);
        setTimeout(() => {
          this.dataSource.paginator = this.paginator;
          this.dataSource.sort = this.sort;
        });
      },
      error: () => this.loading.set(false),
    });
  }

  applyFilter(event: Event) {
    const filterValue = (event.target as HTMLInputElement).value;
    this.dataSource.filter = filterValue.trim().toLowerCase();
  }

  filterByRole(role: string) {
    this.activeRoleChip.set(role);
    this.applyFilters();
  }

  filterByOrganization(orgId: string) {
    this.activeOrgChip.set(orgId);
    this.applyFilters();
  }

  navigateToNew() {
    this.router.navigate(['/admin/accounts/new']);
  }

  viewAccount(row: AccountRow) {
    this.router.navigate(['/admin/accounts', row.accountId], { queryParams: { readonly: 'true' } });
  }

  navigateToEdit(account: AccountRow) {
    this.router.navigate(['/admin/accounts', account.accountId]);
  }

  async deleteAccount(account: AccountRow) {
    const message = this.translate.instant('accounts.deleteConfirm', { name: account.userName });
    if (!await this.confirmService.confirmDelete(message)) return;

    this.accountService.delete(account.accountId).subscribe({
      next: () => {
        this.snackBar.open(this.translate.instant('accounts.removed'), '', { duration: 3000 });
        this.allAccounts = this.allAccounts.filter(a => a.accountId !== account.accountId);
        this.applyFilters();
      },
      error: () => {
        this.snackBar.open(this.translate.instant('accounts.removeError'), '', { duration: 3000 });
      },
    });
  }

  private applyFilters() {
    const role = this.activeRoleChip();
    const orgId = this.activeOrgChip();

    let filtered = this.allAccounts;

    if (role !== 'ALL') {
      filtered = filtered.filter(a => a.roleDescriptions.includes(role));
    }
    if (orgId !== 'ALL') {
      filtered = filtered.filter(a => a.organizationId === orgId);
    }

    this.dataSource.data = filtered;
  }
}
