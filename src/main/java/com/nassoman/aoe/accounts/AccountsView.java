package com.nassoman.aoe.accounts;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.RolesAllowed;

import java.util.List;

/**
 * The admin's list of accounts (UC-032 Main Flow steps 1–3, AF-8).
 */
@Route(value = "admin/accounts", autoLayout = false)
@PageTitle("Accounts | Ashes of Empire")
@RolesAllowed("ADMIN")
public class AccountsView extends PublicPage {

    public static final String NO_MATCH = "No account matches.";

    final TextField search = new TextField();
    final Select<AccountStatus> status = new Select<>();
    final Grid<AccountRow> accounts = new Grid<>();
    private final List<AccountRow> all;

    public AccountsView(AccountAdminService service, AuthenticationContext authentication) {
        useWideColumn();
        all = service.accounts();

        search.setPlaceholder("Search username or email");
        search.setAriaLabel("Search");
        search.setClearButtonVisible(true);
        search.setValueChangeMode(ValueChangeMode.EAGER);
        search.addValueChangeListener(e -> filter());
        status.setItems(AccountStatus.values());
        status.setItemLabelGenerator(s -> s == null ? "All statuses" : s.label());
        status.setEmptySelectionAllowed(true);
        status.setEmptySelectionCaption("All statuses");
        status.setAriaLabel("Status");
        status.addValueChangeListener(e -> filter());
        Div filters = new Div(search, status);
        filters.addClassName("accounts-filters");

        accounts.addComponentColumn(a -> new RouterLink(a.username(), AccountView.class, AccountView.account(a.id())))
                .setHeader("Username").setAutoWidth(true).setFlexGrow(0);
        accounts.addColumn(a -> a.email() == null ? "—" : a.email()).setHeader("Email").setFlexGrow(1);
        accounts.addColumn(a -> a.status().label()).setHeader("Status").setAutoWidth(true).setFlexGrow(0);
        accounts.addColumn(a -> BrowserTime.format(a.createdAt())).setHeader("Created").setAutoWidth(true).setFlexGrow(0);
        accounts.addColumn(AccountRow::parts).setHeader("Games").setAutoWidth(true).setFlexGrow(0);
        accounts.setAllRowsVisible(true);
        accounts.setEmptyStateText(NO_MATCH); // AF-8
        accounts.addItemClickListener(e -> getUI().ifPresent(ui ->
                ui.navigate(AccountView.class, AccountView.account(e.getItem().id()))));
        accounts.addClassName("accounts-grid");
        filter();

        Button logout = new Button("Log out", e -> authentication.logout());
        Div footer = new Div(new RouterLink("Back to start", StartView.class), logout);
        footer.addClassName("public-page-footer");
        addContent(new H1("Accounts"),
                new Paragraph("Every account but yours. Open one to disable, enable, confirm or delete it."),
                filters, accounts, footer);
    }

    /** Main Flow steps 2–3. */
    private void filter() {
        AccountStatus wanted = status.getValue();
        accounts.setItems(all.stream()
                .filter(a -> a.matches(search.getValue()))
                .filter(a -> wanted == null || a.status() == wanted)
                .toList());
    }
}
