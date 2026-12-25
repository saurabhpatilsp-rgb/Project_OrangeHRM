package com.orangehrm.pages;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.microsoft.playwright.options.WaitUntilState;
import com.orangehrm.config.ConfigReader;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Page Object for the OrangeHRM Admin module (System Users, Add/Edit User, Security,
 * Job, Organization, Qualifications, Nationalities, and Corporate Branding).
 */
public class AdminPage {
    public static final String ADMIN_USERS_PATH = "/admin/viewSystemUsers";
    public static final String ADD_SYSTEM_USER_PATH = "/admin/saveSystemUser";
    public static final String JOB_TITLES_PATH = "/admin/viewJobTitleList";
    public static final String PAY_GRADES_PATH = "/admin/viewPayGrades";
    public static final String EMPLOYMENT_STATUS_PATH = "/admin/employmentStatus";
    public static final String GENERAL_INFO_PATH = "/admin/viewOrganizationGeneralInformation";
    public static final String LOCATIONS_PATH = "/admin/viewLocations";
    public static final String SKILLS_PATH = "/admin/viewSkills";
    public static final String EDUCATION_PATH = "/admin/viewEducation";
    public static final String NATIONALITIES_PATH = "/admin/nationality";
    public static final String CORPORATE_BRANDING_PATH = "/admin/addTheme";
    public static final String PIM_EMPLOYEE_LIST_PATH = "/pim/viewEmployeeList";

    private final Page tab;

    // Sidebar & Headings
    private final Locator adminMenuLink;
    private final Locator adminHeader;
    private final Locator systemUsersHeading;
    private final Locator addUserHeading;

    // System Users filter form & actions
    private final Locator usernameInput;
    private final Locator userRoleDropdown;
    private final Locator employeeNameInput;
    private final Locator statusDropdown;
    private final Locator searchButton;
    private final Locator resetButton;
    private final Locator addButton;
    private final Locator toggleFilterButton;
    private final Locator searchFormContainer;

    // Table & Results
    private final Locator recordsFoundLabel;
    private final Locator tableRows;
    private final Locator loader;

    // Add / Edit User form fields
    private final Locator passwordInput;
    private final Locator confirmPasswordInput;
    private final Locator saveButton;
    private final Locator cancelButton;
    private final Locator confirmDeleteButton;
    private final Locator cancelDeleteButton;
    private final Locator deleteSelectedButton;
    private final Locator deleteDialog;

    public AdminPage(Page tab) {
        this.tab = tab;

        this.adminMenuLink = tab.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Admin").setExact(true));
        this.adminHeader = tab.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("Admin").setExact(true));
        this.systemUsersHeading = tab.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("System Users"));
        this.addUserHeading = tab.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("Add User"));

        this.usernameInput = inputGroupByExactLabel("Username").locator("input");
        this.userRoleDropdown = inputGroupByExactLabel("User Role").locator(".oxd-select-text");
        this.employeeNameInput = inputGroupByExactLabel("Employee Name").getByPlaceholder("Type for hints...");
        this.statusDropdown = inputGroupByExactLabel("Status").locator(".oxd-select-text");

        this.searchButton = tab.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Search").setExact(true));
        this.resetButton = tab.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Reset").setExact(true));
        this.addButton = tab.locator("button")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^\\s*Add\\s*$")));
        this.toggleFilterButton = tab.locator(".oxd-table-filter-header-options button");
        this.searchFormContainer = tab.locator(".oxd-table-filter-area");

        this.recordsFoundLabel = tab.locator("span.oxd-text--span")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Record(s)? Found")));
        this.tableRows = tab.locator(".oxd-table-card");
        this.loader = tab.locator(".oxd-form-loader, .oxd-loading-spinner");

        this.passwordInput = inputGroupByExactLabel("Password").locator("input");
        this.confirmPasswordInput = inputGroupByExactLabel("Confirm Password").locator("input");
        this.saveButton = tab.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Save").setExact(true));
        this.cancelButton = tab.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Cancel").setExact(true));
        this.confirmDeleteButton = tab.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Yes, Delete"));
        this.cancelDeleteButton = tab.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("No, Cancel"));
        this.deleteSelectedButton = tab.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Delete Selected"));
        this.deleteDialog = tab.locator(".oxd-dialog-sheet");
    }

    private static final Pattern JS_REGEX_META = Pattern.compile("[.*+?^${}()|\\[\\]\\\\]");
    private static final Pattern RECORDS_COUNT_PATTERN = Pattern.compile("\\((\\d+)\\)");

    private static double defaultTimeoutMs() {
        return ConfigReader.getDouble("timeout.ms", 30000);
    }

    private static String apiGetSubstringForPath(String path) {
        if (ADMIN_USERS_PATH.equals(path)) return "/api/v2/admin/users";
        if (JOB_TITLES_PATH.equals(path)) return "/api/v2/admin/job-titles";
        if (PAY_GRADES_PATH.equals(path)) return "/api/v2/admin/pay-grades";
        if (EMPLOYMENT_STATUS_PATH.equals(path)) return "/api/v2/admin/employment-statuses";
        if (GENERAL_INFO_PATH.equals(path)) return "/api/v2/admin/organization";
        if (LOCATIONS_PATH.equals(path)) return "/api/v2/admin/locations";
        if (SKILLS_PATH.equals(path)) return "/api/v2/admin/skills";
        if (EDUCATION_PATH.equals(path)) return "/api/v2/admin/education";
        if (NATIONALITIES_PATH.equals(path)) return "/api/v2/admin/nationalities";
        if (CORPORATE_BRANDING_PATH.equals(path)) return "/api/v2/admin/theme";
        if (PIM_EMPLOYEE_LIST_PATH.equals(path)) return "/api/v2/pim/employees";
        return null;
    }

    private static String queryParamValue(String url, String key) {
        int qIdx = url.indexOf('?');
        if (qIdx < 0) {
            return null;
        }
        String query = url.substring(qIdx + 1);
        int hashIdx = query.indexOf('#');
        if (hashIdx >= 0) {
            query = query.substring(0, hashIdx);
        }
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eqIdx = pair.indexOf('=');
            String k = eqIdx >= 0 ? pair.substring(0, eqIdx) : pair;
            String decodedKey = URLDecoder.decode(k, StandardCharsets.UTF_8);
            if (decodedKey.equals(key)) {
                String rawVal = eqIdx >= 0 ? pair.substring(eqIdx + 1) : "";
                return URLDecoder.decode(rawVal, StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private boolean matchesActiveSystemUsersFilters(String url) {
        if (!url.contains("/api/v2/admin/users")) {
            return false;
        }
        String usernameVal = usernameInput.inputValue().trim();
        if (!usernameVal.isEmpty()) {
            String param = queryParamValue(url, "username");
            if (param == null || !param.equals(usernameVal)) {
                return false;
            }
        }
        String roleVal = userRoleDropdown.innerText().trim();
        if ("Admin".equals(roleVal)) {
            if (!"1".equals(queryParamValue(url, "userRoleId"))) {
                return false;
            }
        } else if ("ESS".equals(roleVal)) {
            if (!"2".equals(queryParamValue(url, "userRoleId"))) {
                return false;
            }
        }
        String statusVal = statusDropdown.innerText().trim();
        if ("Enabled".equals(statusVal)) {
            if (!"1".equals(queryParamValue(url, "status"))) {
                return false;
            }
        } else if ("Disabled".equals(statusVal)) {
            if (!"0".equals(queryParamValue(url, "status"))) {
                return false;
            }
        }
        String empVal = employeeNameInput.inputValue().trim();
        if (!empVal.isEmpty()) {
            if (queryParamValue(url, "empNumber") == null && queryParamValue(url, "employeeName") == null) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesUnfilteredSystemUsers(String url) {
        return url.contains("/api/v2/admin/users")
                && queryParamValue(url, "username") == null
                && queryParamValue(url, "userRoleId") == null
                && queryParamValue(url, "status") == null
                && queryParamValue(url, "empNumber") == null
                && queryParamValue(url, "employeeName") == null;
    }

    private boolean matchesActiveLocationsFilters(String url) {
        if (!url.contains("/api/v2/admin/locations")) {
            return false;
        }
        String nameVal = inputByExactLabel("Name").inputValue().trim();
        if (!nameVal.isEmpty()) {
            String param = queryParamValue(url, "name");
            if (param == null || !param.equals(nameVal)) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesUnfilteredLocations(String url) {
        return url.contains("/api/v2/admin/locations")
                && queryParamValue(url, "name") == null
                && queryParamValue(url, "city") == null
                && queryParamValue(url, "countryCode") == null;
    }

    private static Predicate<Response> apiGetMatcher(String substring) {
        return r -> r.url().contains(substring)
                && "GET".equals(r.request().method())
                && (r.status() == 200 || r.status() == 304);
    }

    public static Pattern exactTextPattern(String text) {
        String escaped = JS_REGEX_META.matcher(text).replaceAll("\\\\$0");
        return Pattern.compile("^\\s*" + escaped + "\\s*$");
    }

    public Locator inputGroupByExactLabel(String labelText) {
        Locator exactLabel = tab.locator("label")
                .filter(new Locator.FilterOptions().setHasText(exactTextPattern(labelText)));
        return tab.locator(".oxd-input-group").filter(new Locator.FilterOptions().setHas(exactLabel));
    }

    public Locator inputByExactLabel(String labelText) {
        return inputGroupByExactLabel(labelText).locator("input");
    }

    public Locator textareaByExactLabel(String labelText) {
        return inputGroupByExactLabel(labelText).locator("textarea");
    }

    public Locator selectByExactLabel(String labelText) {
        return inputGroupByExactLabel(labelText).locator(".oxd-select-text");
    }

    public void waitForLoaderToDisappear() {
        try {
            tab.waitForTimeout(300);
            loader.first().waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.HIDDEN)
                    .setTimeout(20000));
        } catch (Exception ignored) {
            // Loader may not appear or already disappeared.
        }
    }

    // Navigation

    public void navigateFromMenu() {
        adminMenuLink.click();
        waitForLoaderToDisappear();
    }

    public void navigateToPath(String path) {
        String current = tab.url();
        String sourceUrl = (current != null && current.contains("/web/index.php/"))
                ? current
                : ConfigReader.get("base.url");
        int idx = sourceUrl.indexOf("/web/index.php/");
        String targetUrl = idx >= 0
                ? sourceUrl.substring(0, idx + "/web/index.php".length()) + path
                : sourceUrl.replace("/auth/login", path);
        String apiSubstring = apiGetSubstringForPath(path);
        Page.NavigateOptions navOptions = new Page.NavigateOptions()
                .setWaitUntil(WaitUntilState.DOMCONTENTLOADED);
        int maxAttempts = 2;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                if (apiSubstring != null) {
                    try {
                        tab.waitForResponse(
                                r -> apiGetMatcher(apiSubstring).test(r) || r.url().contains("/auth/login"),
                                new Page.WaitForResponseOptions().setTimeout(defaultTimeoutMs()),
                                () -> tab.navigate(targetUrl, navOptions));
                    } catch (Exception e) {
                        if (tab.url().startsWith("chrome-error://")) {
                            throw e;
                        }
                        // Redirected (e.g. unauthenticated -> login) or slow/cached response.
                    }
                } else {
                    tab.navigate(targetUrl, navOptions);
                }
                if (tab.url().startsWith("chrome-error://")) {
                    throw new IllegalStateException("Navigation landed on error page: " + tab.url());
                }
                break;
            } catch (RuntimeException e) {
                if (attempt == maxAttempts) {
                    throw e;
                }
                tab.waitForTimeout(1000);
            }
        }
        waitForLoaderToDisappear();
    }

    public void navigateDirectly() {
        navigateToPath(ADMIN_USERS_PATH);
    }

    public void openTopbarDropdownOption(String tabName, String menuOption) {
        tab.locator(".oxd-topbar-body-nav-tab")
                .filter(new Locator.FilterOptions().setHasText(exactTextPattern(tabName)))
                .click();
        tab.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName(menuOption).setExact(true)).click();
        waitForLoaderToDisappear();
    }

    public void openTopbarLink(String linkName) {
        tab.locator(".oxd-topbar-body-nav-tab-item")
                .filter(new Locator.FilterOptions().setHasText(exactTextPattern(linkName)))
                .click();
        waitForLoaderToDisappear();
    }

    public Locator getTopbarTab(String tabName) {
        return tab.locator(".oxd-topbar-body-nav-tab")
                .filter(new Locator.FilterOptions().setHasText(exactTextPattern(tabName)));
    }

    // Headers & Buttons

    public Locator getAdminHeader() {
        return adminHeader;
    }

    public Locator getSystemUsersHeading() {
        return systemUsersHeading;
    }

    public Locator getAddUserHeading() {
        return addUserHeading;
    }

    public Locator getAddButton() {
        return addButton;
    }

    public Locator getSearchButton() {
        return searchButton;
    }

    public Locator getResetButton() {
        return resetButton;
    }

    public Locator getUsernameInput() {
        return usernameInput;
    }

    public Locator getUserRoleDropdown() {
        return userRoleDropdown;
    }

    public Locator getStatusDropdown() {
        return statusDropdown;
    }

    public Locator getSearchFormContainer() {
        return searchFormContainer;
    }

    public Locator getRecordsFoundLabel() {
        return recordsFoundLabel;
    }

    public int getRecordsFoundCount() {
        recordsFoundLabel.waitFor();
        String text = recordsFoundLabel.innerText().trim();
        if (text.contains("No Records Found")) {
            return 0;
        }
        Matcher matcher = RECORDS_COUNT_PATTERN.matcher(text);
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        throw new IllegalStateException("Unexpected records count text: " + text);
    }

    public Locator getTableRows() {
        return tableRows;
    }

    public List<String> getColumnValues(int columnIndex) {
        return tableRows.locator(".oxd-table-cell:nth-child(" + (columnIndex + 1) + ")")
                .allInnerTexts().stream().map(String::trim).toList();
    }

    public String getCellText(Locator row, int columnIndex) {
        return row.locator(".oxd-table-cell").nth(columnIndex).innerText().trim();
    }

    public void toggleSearchPanel() {
        toggleFilterButton.click();
    }

    // Search & Filter

    public void enterUsername(String username) {
        usernameInput.fill(username);
    }

    public void selectUserRole(String role) {
        userRoleDropdown.click();
        tab.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(role).setExact(true)).click();
        userRoleDropdown.filter(new Locator.FilterOptions().setHasText(exactTextPattern(role))).waitFor();
    }

    public void selectStatus(String status) {
        statusDropdown.click();
        tab.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(status).setExact(true)).click();
        statusDropdown.filter(new Locator.FilterOptions().setHasText(exactTextPattern(status))).waitFor();
    }

    public String selectEmployeeFromHint(String hintText) {
        double timeoutMs = ConfigReader.getDouble("timeout.ms", 30000);
        employeeNameInput.click();
        employeeNameInput.fill(hintText);
        tab.waitForFunction(
                "() => { const opts = Array.from(document.querySelectorAll('.oxd-autocomplete-option')); "
                        + "return opts.some(o => { const t = o.innerText.trim(); "
                        + "return t.length > 0 && !t.includes('Searching') && !t.includes('No Records Found'); }); }",
                null,
                new Page.WaitForFunctionOptions().setTimeout(timeoutMs));
        Locator options = tab.locator(".oxd-autocomplete-option");
        int count = options.count();
        for (int i = 0; i < count; i++) {
            String text = options.nth(i).innerText().trim();
            if (!text.isEmpty() && !text.contains("Searching") && !text.contains("No Records Found")) {
                options.nth(i).click();
                return text;
            }
        }
        throw new IllegalStateException("No employee suggestion found for hint: " + hintText);
    }

    public void enterEmployeeNameRaw(String name) {
        employeeNameInput.fill(name);
    }

    public Locator getAutocompleteOptions() {
        return tab.locator(".oxd-autocomplete-option");
    }

    public List<String> getDropdownOptions(Locator dropdown) {
        dropdown.click();
        Locator options = tab.locator(".oxd-select-dropdown .oxd-select-option");
        options.first().waitFor();
        try {
            // Wait for async option lists (e.g. PIM Job Title / Employment Status) beyond "-- Select --"
            options.nth(1).waitFor(new Locator.WaitForOptions().setTimeout(5000));
        } catch (Exception ignored) {
            // Dropdown may legitimately contain only one option.
        }
        List<String> texts = options.allInnerTexts().stream().map(String::trim).toList();
        dropdown.click();
        return texts;
    }

    public void selectDropdownOption(Locator dropdown, String optionText) {
        dropdown.click();
        tab.locator(".oxd-select-dropdown .oxd-select-option")
                .filter(new Locator.FilterOptions().setHasText(exactTextPattern(optionText)))
                .click();
        dropdown.filter(new Locator.FilterOptions().setHasText(exactTextPattern(optionText))).waitFor();
    }

    public void clickSearch() {
        String currentUrl = tab.url();
        double timeoutMs = defaultTimeoutMs();
        if (currentUrl.contains(ADMIN_USERS_PATH)) {
            tab.waitForResponse(
                    r -> "GET".equals(r.request().method())
                            && (r.status() == 200 || r.status() == 304)
                            && matchesActiveSystemUsersFilters(r.url()),
                    new Page.WaitForResponseOptions().setTimeout(timeoutMs),
                    searchButton::click);
        } else if (currentUrl.contains(LOCATIONS_PATH)) {
            tab.waitForResponse(
                    r -> "GET".equals(r.request().method())
                            && (r.status() == 200 || r.status() == 304)
                            && matchesActiveLocationsFilters(r.url()),
                    new Page.WaitForResponseOptions().setTimeout(timeoutMs),
                    searchButton::click);
        } else {
            try {
                tab.waitForResponse(
                        apiGetMatcher("/api/v2/admin/"),
                        new Page.WaitForResponseOptions().setTimeout(15000),
                        searchButton::click);
            } catch (Exception ignored) {
                // Non-API or validation-only search
            }
        }
        waitForLoaderToDisappear();
        tab.waitForTimeout(250);
    }

    public void clickReset() {
        String currentUrl = tab.url();
        double timeoutMs = defaultTimeoutMs();
        if (currentUrl.contains(ADMIN_USERS_PATH)) {
            tab.waitForResponse(
                    r -> "GET".equals(r.request().method())
                            && (r.status() == 200 || r.status() == 304)
                            && matchesUnfilteredSystemUsers(r.url()),
                    new Page.WaitForResponseOptions().setTimeout(timeoutMs),
                    resetButton::click);
        } else if (currentUrl.contains(LOCATIONS_PATH)) {
            tab.waitForResponse(
                    r -> "GET".equals(r.request().method())
                            && (r.status() == 200 || r.status() == 304)
                            && matchesUnfilteredLocations(r.url()),
                    new Page.WaitForResponseOptions().setTimeout(timeoutMs),
                    resetButton::click);
        } else {
            try {
                tab.waitForResponse(
                        apiGetMatcher("/api/v2/admin/"),
                        new Page.WaitForResponseOptions().setTimeout(15000),
                        resetButton::click);
            } catch (Exception ignored) {
                // Fallback if reset does not trigger an API call
            }
        }
        waitForLoaderToDisappear();
        tab.waitForTimeout(250);
    }

    public void searchByUsername(String username) {
        recordsFoundLabel.waitFor();
        usernameInput.click();
        usernameInput.fill(username);
        // Ensure input kept its value (guards against late Vue hydration resets)
        if (!username.equals(usernameInput.inputValue())) {
            usernameInput.fill(username);
        }
        clickSearch();
    }

    // Add / Edit / Delete System Users

    public void clickAdd() {
        addButton.click();
    }

    public void enterPassword(String password) {
        passwordInput.fill(password);
    }

    public void enterConfirmPassword(String confirmPassword) {
        confirmPasswordInput.fill(confirmPassword);
    }

    public void clickSave() {
        saveButton.click();
    }

    public void clickCancel() {
        cancelButton.click();
    }

    public void addSystemUser(String role, String employeeHint, String status,
                              String username, String password, String confirmPassword) {
        clickAdd();
        addUserHeading.waitFor();
        selectUserRole(role);
        selectEmployeeFromHint(employeeHint);
        selectStatus(status);
        enterUsername(username);
        enterPassword(password);
        enterConfirmPassword(confirmPassword);
        clickSave();
    }

    public Locator getUserRowByUsername(String username) {
        Locator usernameCell = tab.locator("div.oxd-table-cell:nth-child(2)")
                .filter(new Locator.FilterOptions().setHasText(exactTextPattern(username)));
        return tableRows.filter(new Locator.FilterOptions().setHas(usernameCell));
    }

    public void editUserByUsername(String username) {
        getUserRowByUsername(username).locator("button:has(i.bi-pencil-fill)").click();
        waitForLoaderToDisappear();
    }

    public Locator getTrashButtonForRow(Locator row) {
        return row.locator("button:has(i.bi-trash)");
    }

    public void clickTrashForRow(Locator row) {
        getTrashButtonForRow(row).click();
    }

    public void clickConfirmDelete() {
        confirmDeleteButton.click();
    }

    public void clickCancelDelete() {
        cancelDeleteButton.click();
    }

    public Locator getDeleteDialog() {
        return deleteDialog;
    }

    public void selectRowCheckbox(Locator row) {
        row.locator(".oxd-checkbox-wrapper").click();
    }

    public Locator getDeleteSelectedButton() {
        return deleteSelectedButton;
    }

    public void deleteSelectedRows() {
        deleteSelectedButton.click();
        confirmDeleteButton.click();
    }

    public void deleteUserByUsername(String username) {
        getUserRowByUsername(username).locator("button:has(i.bi-trash)").click();
        deleteDialog.waitFor();
        confirmDeleteButton.click();
    }

    public Locator getChangePasswordCheckbox() {
        return tab.locator(".oxd-checkbox-wrapper").first();
    }

    // Generic Sub-Module Helpers (Job, Organization, Qualifications, Nationalities, Branding)

    public Locator getRowByExactName(String name) {
        return getUserRowByUsername(name);
    }

    public void editRowByName(String name) {
        getRowByExactName(name).locator("button:has(i.bi-pencil-fill)").click();
        waitForLoaderToDisappear();
    }

    public void deleteRowByName(String name) {
        getRowByExactName(name).locator("button:has(i.bi-trash)").click();
        deleteDialog.waitFor();
        confirmDeleteButton.click();
    }

    public void confirmDeleteAndWaitForUsersRefresh() {
        tab.waitForResponse(
                apiGetMatcher("/api/v2/admin/users"),
                new Page.WaitForResponseOptions().setTimeout(defaultTimeoutMs()),
                confirmDeleteButton::click);
        waitForLoaderToDisappear();
    }

    public Locator getEditSwitch() {
        return tab.locator(".oxd-switch-input");
    }

    public Locator getBrandingFileInputs() {
        return tab.locator("input[type='file']");
    }

    public void uploadFile(Locator fileInput, Path filePath) {
        fileInput.setInputFiles(filePath);
    }

    public Locator getButtonByName(String name) {
        return tab.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name).setExact(true));
    }

    public void dismissToasts() {
        try {
            // Execute atomically in the browser so auto-dismissing toasts cannot stall click() for timeout.ms
            tab.evaluate("() => document.querySelectorAll('.oxd-toast-close').forEach(btn => btn.click())");
        } catch (Exception ignored) {
            // Toast may disappear or page may be transitioning.
        }
    }

    // Feedback & Validation

    public Locator getToastMessage(String expectedText) {
        return tab.locator(".oxd-toast").filter(new Locator.FilterOptions().setHasText(expectedText));
    }

    public Locator getRequiredFieldErrors() {
        return tab.locator(".oxd-input-field-error-message")
                .filter(new Locator.FilterOptions().setHasText("Required"));
    }

    public Locator getFieldErrorMessage(String errorText) {
        return tab.locator(".oxd-input-field-error-message")
                .filter(new Locator.FilterOptions().setHasText(errorText));
    }

    public Locator getAllFieldErrors() {
        return tab.locator(".oxd-input-field-error-message");
    }

    public Locator getPageHeading(String headingName) {
        return tab.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(headingName));
    }
}
