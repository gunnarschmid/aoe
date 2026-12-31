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
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.RolesAllowed;

import java.util.List;

/**
 * The admin's list of accounts (UC-032 Main Flow steps 1–3, AF-8).
 */
@Route(value = "admin/accounts", autoLayout = false)
@RolesAllowed("ADMIN")
public class AccountsView extends PublicPage implements HasDynamicTitle {

    /** Key of the empty-state text (AF-8). */
    public static final String NO_MATCH = "accounts.noMatch";

    final TextField search = new TextField();
    final Select<AccountStatus> status = new Select<>();
    final Grid<AccountRow> accounts = new Grid<>();
    private final List<AccountRow> all;

    public AccountsView(AccountAdminService service, AuthenticationContext authentication) {
        useWideColumn();
        all = service.accounts();

        search.setPlaceholder(getTranslation("accounts.searchPlaceholder"));
        search.setAriaLabel(getTranslation("accounts.search"));
        search.setClearButtonVisible(true);
        search.setValueChangeMode(ValueChangeMode.EAGER);
        search.addValueChangeListener(e -> filter());
        status.setItems(AccountStatus.values());
        status.setItemLabelGenerator(s -> s == null ? getTranslation("accounts.allStatuses") : s.label());
        status.setEmptySelectionAllowed(true);
        status.setEmptySelectionCaption(getTranslation("accounts.allStatuses"));
        status.setAriaLabel(getTranslation("accounts.status"));
        status.addValueChangeListener(e -> filter());
        Div filters = new Div(search, status);
        filters.addClassName("accounts-filters");

        accounts.addComponentColumn(a -> new RouterLink(a.username(), AccountView.class, AccountView.account(a.id())))
                .setHeader(getTranslation("accounts.username")).setAutoWidth(true).setFlexGrow(0);
        accounts.addColumn(a -> a.email() == null ? "—" : a.email()).setHeader(getTranslation("accounts.email"))
                .setFlexGrow(1);
        accounts.addColumn(a -> a.status().label()).setHeader(getTranslation("accounts.status")).setAutoWidth(true)
                .setFlexGrow(0);
        accounts.addColumn(a -> BrowserTime.format(a.createdAt())).setHeader(getTranslation("accounts.created"))
                .setAutoWidth(true).setFlexGrow(0);
        accounts.addColumn(AccountRow::parts).setHeader(getTranslation("accounts.games")).setAutoWidth(true)
                .setFlexGrow(0);
        accounts.setAllRowsVisible(true);
        accounts.setEmptyStateText(getTranslation(NO_MATCH)); // AF-8
        accounts.addItemClickListener(e -> getUI().ifPresent(ui ->
                ui.navigate(AccountView.class, AccountView.account(e.getItem().id()))));
        accounts.addClassName("accounts-grid");
        filter();

        Button logout = new Button(getTranslation("common.logOut"), e -> authentication.logout());
        Div footer = new Div(new RouterLink(getTranslation("common.backToStart"), StartView.class), logout);
        footer.addClassName("public-page-footer");
        addContent(new H1(getTranslation("accounts.title")),
                new Paragraph(getTranslation("accounts.intro")),
                filters, accounts, footer);
    }

    @Override
    public String getPageTitle() {
        return getTranslation("accounts.pageTitle");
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
