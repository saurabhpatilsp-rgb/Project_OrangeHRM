package com.orangehrm.tests;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.assertions.PageAssertions;
import com.microsoft.playwright.options.WaitUntilState;
import com.orangehrm.config.ConfigReader;
import com.orangehrm.factory.PlaywrightFactory;
import com.orangehrm.listeners.TestListener;
import com.orangehrm.pages.AdminPage;
import com.orangehrm.pages.LoginPage;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Listeners;
import org.testng.annotations.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * Standalone Automated UI test suite for all 6 OrangeHRM Admin tabs (18 important tests):
 * 1. User Management (8 tests): Search, Role Filter, Status Filter, Reset, Mandatory/Duplicate
 *    validation, Password validation, full Add->Edit->Search->Delete lifecycle, Admin self-delete protection
 * 2. Job (3 tests): Job Titles CRUD, Pay Grades CRUD, Employment Status CRUD
 * 3. Organization (2 tests): General Information validation, Locations validation & CRUD
 * 4. Qualifications (2 tests): Skills & Education CRUD + duplicate checks
 * 5. Nationalities (2 tests): Alphabetical sorting CRUD + duplicate validation
 * 6. Corporate Branding (1 test): Controls + oversized image file validation
 *
 * Runs standalone directly from AdminTest.java (no testng.xml required).
 */
@Listeners(TestListener.class)
public class AdminTest {
    private static final String DEFAULT_USERNAME = ConfigReader.get("default.username", "Admin");
    private static final String DEFAULT_PASSWORD = ConfigReader.get("default.password", "admin123");
    private static final double DEFAULT_TIMEOUT_MS = ConfigReader.getDouble("timeout.ms", 30000);
    private static final double NAV_TIMEOUT_MS =
            ConfigReader.getDouble("navigation.timeout.ms", Math.max(DEFAULT_TIMEOUT_MS, 120000));
    private static final String SAMPLE_PASSWORD = "TestPass@123";
    private static final AtomicInteger UNIQUE_SEQ = new AtomicInteger(1);

    private Page page;
    private AdminPage adminPage;
    private boolean onFreshAdminPage;

    private Page getPage() {
        return page;
    }

    private LocatorAssertions.IsVisibleOptions visibleWait() {
        return new LocatorAssertions.IsVisibleOptions().setTimeout(DEFAULT_TIMEOUT_MS);
    }

    private LocatorAssertions.HasTextOptions hasTextWait() {
        return new LocatorAssertions.HasTextOptions().setTimeout(DEFAULT_TIMEOUT_MS);
    }

    private LocatorAssertions.HasValueOptions hasValueWait() {
        return new LocatorAssertions.HasValueOptions().setTimeout(DEFAULT_TIMEOUT_MS);
    }

    private PageAssertions.HasURLOptions urlWait() {
        return new PageAssertions.HasURLOptions().setTimeout(DEFAULT_TIMEOUT_MS);
    }

    private static String uniqueId() {
        return (System.currentTimeMillis() % 1_000_000L) + "_" + UNIQUE_SEQ.getAndIncrement();
    }

    private void assertAdminUsersPageReady() {
        assertAdminUsersPageReady(DEFAULT_TIMEOUT_MS);
    }

    private void assertAdminUsersPageReady(double timeoutMs) {
        assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewSystemUsers"),
                new PageAssertions.HasURLOptions().setTimeout(timeoutMs));
        LocatorAssertions.IsVisibleOptions visible = new LocatorAssertions.IsVisibleOptions().setTimeout(timeoutMs);
        assertThat(adminPage.getSystemUsersHeading()).isVisible(visible);
        assertThat(adminPage.getAddButton()).isVisible(visible);
    }

    private List<String> waitForColumnValuesMatch(int columnIndex, String expectedValue) {
        long deadline = System.currentTimeMillis() + (long) DEFAULT_TIMEOUT_MS;
        List<String> values;
        while (true) {
            values = adminPage.getColumnValues(columnIndex);
            if (!values.isEmpty() && values.stream().allMatch(expectedValue::equals)) {
                return values;
            }
            if (System.currentTimeMillis() >= deadline) {
                return values;
            }
            getPage().waitForTimeout(200);
        }
    }

    private void loginToDashboard() {
        LoginPage loginPage = new LoginPage(getPage());
        // Wait for OrangeHRM Vue SPA login form to finish mounting after slow initial JS/i18n loads
        getPage().getByPlaceholder("Username").waitFor(new Locator.WaitForOptions().setTimeout(NAV_TIMEOUT_MS));
        loginPage.login(DEFAULT_USERNAME, DEFAULT_PASSWORD);
        assertThat(getPage()).hasURL(Pattern.compile(".*/dashboard/index"),
                new PageAssertions.HasURLOptions().setTimeout(NAV_TIMEOUT_MS));
    }

    private void deleteTempUserSafely(String username) {
        try {
            adminPage.dismissToasts();
            adminPage.navigateDirectly();
            adminPage.searchByUsername(username);
            Locator row = adminPage.getUserRowByUsername(username);
            if (row.count() > 0 && row.first().isVisible()) {
                adminPage.deleteUserByUsername(username);
                adminPage.getToastMessage("Successfully Deleted").waitFor(
                        new Locator.WaitForOptions().setTimeout(10000));
            }
        } catch (Exception ignored) {
            // Cleanup should not mask the original test failure.
        }
    }

    private void deleteRowByNameSafely(String path, String name) {
        try {
            adminPage.dismissToasts();
            adminPage.navigateToPath(path);
            Locator row = adminPage.getRowByExactName(name);
            if (row.count() > 0 && row.first().isVisible()) {
                adminPage.deleteRowByName(name);
                adminPage.getToastMessage("Successfully Deleted").waitFor(
                        new Locator.WaitForOptions().setTimeout(10000));
            }
        } catch (Exception ignored) {
            // Cleanup should not mask the original test failure.
        }
    }

    @BeforeClass(alwaysRun = true)
    public void setUpClass() {
        page = PlaywrightFactory.initPage();
        page.setDefaultTimeout(DEFAULT_TIMEOUT_MS);
        adminPage = new AdminPage(getPage());

        int maxAttempts = 2;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                String currentUrl = getPage().url();
                if (currentUrl == null || currentUrl.startsWith("chrome-error://")
                        || (!currentUrl.contains("/auth/login") && !currentUrl.contains("/dashboard/index")
                                && !currentUrl.contains("/admin/viewSystemUsers"))) {
                    getPage().navigate(ConfigReader.get("base.url"),
                            new Page.NavigateOptions()
                                    .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                                    .setTimeout(NAV_TIMEOUT_MS));
                    currentUrl = getPage().url();
                }
                if (currentUrl.contains("/auth/login")) {
                    loginToDashboard();
                    currentUrl = getPage().url();
                }
                if (currentUrl.contains("/dashboard/index")) {
                    adminPage.navigateFromMenu();
                } else {
                    adminPage.navigateDirectly();
                }
                assertAdminUsersPageReady(NAV_TIMEOUT_MS);
                onFreshAdminPage = true;
                return;
            } catch (RuntimeException | AssertionError e) {
                if (attempt == maxAttempts) {
                    throw e;
                }
                getPage().waitForTimeout(1000);
            }
        }
    }

    @BeforeMethod(alwaysRun = true)
    public void ensureOnAdminUsersPage() {
        if (onFreshAdminPage) {
            onFreshAdminPage = false;
            return;
        }
        int maxAttempts = 2;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                adminPage.dismissToasts();
                adminPage.navigateDirectly();
                // Automatically re-authenticate if the OrangeHRM demo session expired mid-suite
                if (getPage().url().contains("/auth/login")) {
                    loginToDashboard();
                    adminPage.navigateDirectly();
                }
                assertAdminUsersPageReady(NAV_TIMEOUT_MS);
                return;
            } catch (RuntimeException | AssertionError e) {
                if (attempt == maxAttempts) {
                    throw e;
                }
                getPage().waitForTimeout(1000);
            }
        }
    }

    @AfterClass(alwaysRun = true)
    public void tearDownClass() {
        PlaywrightFactory.close();
    }

    // =========================================================================
    // 1. User Management (Tests 1 - 8)
    // =========================================================================

    @Test(priority = 1, description = "TC_ADMIN_001: User Management: Valid username search returns single Admin record")
    public void searchValidUsername() {
        adminPage.searchByUsername(DEFAULT_USERNAME);

        assertThat(adminPage.getRecordsFoundLabel()).hasText(Pattern.compile("\\(1\\) Record(s)? Found"), hasTextWait());
        assertThat(adminPage.getTableRows()).hasCount(1,
                new LocatorAssertions.HasCountOptions().setTimeout(DEFAULT_TIMEOUT_MS));
        assertThat(adminPage.getUserRowByUsername(DEFAULT_USERNAME)).isVisible(visibleWait());
    }

    @Test(priority = 2, description = "TC_ADMIN_002: User Management: User Role filter returns only matching Admin or ESS rows")
    public void filterByUserRole() {
        adminPage.selectUserRole("Admin");
        adminPage.clickSearch();
        assertThat(adminPage.getTableRows().first()).isVisible(visibleWait());
        List<String> adminRoles = waitForColumnValuesMatch(2, "Admin");
        Assert.assertFalse(adminRoles.isEmpty(), "Expected at least one Admin row");
        Assert.assertTrue(adminRoles.stream().allMatch("Admin"::equals),
                "Expected all rows to have role 'Admin', got: " + adminRoles);

        adminPage.clickReset();
        adminPage.selectUserRole("ESS");
        adminPage.clickSearch();
        String countText = adminPage.getRecordsFoundLabel().innerText().trim();
        if (!countText.contains("No Records Found")) {
            List<String> essRoles = waitForColumnValuesMatch(2, "ESS");
            Assert.assertTrue(essRoles.stream().allMatch("ESS"::equals),
                    "Expected all rows to have role 'ESS', got: " + essRoles);
        }
    }

    @Test(priority = 3, description = "TC_ADMIN_003: User Management: Status filter returns only matching Enabled or Disabled rows")
    public void filterByStatus() {
        adminPage.selectStatus("Enabled");
        adminPage.clickSearch();
        assertThat(adminPage.getTableRows().first()).isVisible(visibleWait());
        List<String> enabledStatuses = waitForColumnValuesMatch(4, "Enabled");
        Assert.assertFalse(enabledStatuses.isEmpty(), "Expected at least one Enabled user");
        Assert.assertTrue(enabledStatuses.stream().allMatch("Enabled"::equals),
                "Expected all rows to have status 'Enabled', got: " + enabledStatuses);

        adminPage.clickReset();
        adminPage.selectStatus("Disabled");
        adminPage.clickSearch();
        if (adminPage.getRecordsFoundCount() > 0) {
            List<String> disabledStatuses = waitForColumnValuesMatch(4, "Disabled");
            Assert.assertTrue(disabledStatuses.stream().allMatch("Disabled"::equals),
                    "Expected all rows to have status 'Disabled', got: " + disabledStatuses);
        } else {
            assertThat(adminPage.getRecordsFoundLabel()).hasText("No Records Found", hasTextWait());
        }
    }

    @Test(priority = 4, description = "TC_ADMIN_004: User Management: Reset button clears filters and reloads unfiltered user list")
    public void resetFilterClearsSearchFields() {
        adminPage.enterUsername("tempFilterCheck");
        adminPage.selectUserRole("ESS");
        adminPage.selectStatus("Enabled");
        assertThat(adminPage.getUsernameInput()).hasValue("tempFilterCheck", hasValueWait());

        adminPage.clickSearch();
        assertThat(adminPage.getRecordsFoundLabel()).hasText("No Records Found", hasTextWait());

        adminPage.clickReset();

        assertThat(adminPage.getUsernameInput()).hasValue("", hasValueWait());
        assertThat(adminPage.getUserRoleDropdown()).hasText("-- Select --", hasTextWait());
        assertThat(adminPage.getStatusDropdown()).hasText("-- Select --", hasTextWait());
        assertThat(adminPage.getRecordsFoundLabel()).hasText(Pattern.compile("\\(\\d+\\) Record(s)? Found"), hasTextWait());
        Assert.assertTrue(adminPage.getRecordsFoundCount() > 0,
                "Expected full user list to reload after Reset");
        assertThat(adminPage.getUserRowByUsername(DEFAULT_USERNAME)).isVisible(visibleWait());
    }

    @Test(priority = 5, description = "TC_ADMIN_005: User Management: Empty form shows Required errors and duplicate username shows Already exists")
    public void addUserEmptyAndDuplicateValidation() {
        adminPage.clickAdd();
        assertThat(getPage()).hasURL(Pattern.compile(".*/admin/saveSystemUser"), urlWait());
        assertThat(adminPage.getAddUserHeading()).isVisible(visibleWait());

        adminPage.clickSave();
        assertThat(adminPage.getRequiredFieldErrors().nth(4)).isVisible(visibleWait());

        adminPage.enterUsername(DEFAULT_USERNAME);
        adminPage.clickSave();
        assertThat(adminPage.getFieldErrorMessage("Already exists")).isVisible(visibleWait());

        adminPage.clickCancel();
        assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewSystemUsers"), urlWait());
    }

    @Test(priority = 6, description = "TC_ADMIN_006: User Management: Short, no-number, and mismatched passwords show validation errors")
    public void addUserPasswordValidation() {
        adminPage.clickAdd();
        assertThat(getPage()).hasURL(Pattern.compile(".*/admin/saveSystemUser"), urlWait());

        adminPage.enterPassword("abc");
        adminPage.enterConfirmPassword("Different@456");
        adminPage.clickSave();
        assertThat(adminPage.getFieldErrorMessage("Should have at least 7 characters")).isVisible(visibleWait());
        assertThat(adminPage.getFieldErrorMessage("Passwords do not match")).isVisible(visibleWait());

        adminPage.enterPassword("abcdefg");
        adminPage.enterConfirmPassword("abcdefg");
        adminPage.clickSave();
        assertThat(adminPage.getFieldErrorMessage("minimum 1 number")).isVisible(visibleWait());

        adminPage.clickCancel();
        assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewSystemUsers"), urlWait());
    }

    @Test(priority = 7, description = "TC_ADMIN_007: User Management: Full CRUD lifecycle (Add -> Search -> Edit Role -> Delete)")
    public void addEditSearchAndDeleteUserLifecycle() {
        String username = "auto_um_" + uniqueId();
        boolean deleted = false;
        try {
            adminPage.addSystemUser("ESS", "a", "Enabled", username, SAMPLE_PASSWORD, SAMPLE_PASSWORD);
            assertThat(adminPage.getToastMessage("Successfully Saved")).isVisible(visibleWait());
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewSystemUsers"), urlWait());

            adminPage.dismissToasts();
            adminPage.searchByUsername(username);
            assertThat(adminPage.getUserRowByUsername(username)).isVisible(visibleWait());

            adminPage.editUserByUsername(username);
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/saveSystemUser/\\d+"), urlWait());
            assertThat(adminPage.getUsernameInput()).hasValue(username, hasValueWait());
            adminPage.selectUserRole("Admin");
            adminPage.clickSave();
            assertThat(adminPage.getToastMessage("Successfully Updated")).isVisible(visibleWait());
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewSystemUsers"), urlWait());

            adminPage.dismissToasts();
            adminPage.searchByUsername(username);
            Locator updatedRow = adminPage.getUserRowByUsername(username);
            assertThat(updatedRow).isVisible(visibleWait());
            assertThat(updatedRow.locator(".oxd-table-cell").nth(2)).hasText("Admin", hasTextWait());

            adminPage.deleteUserByUsername(username);
            assertThat(adminPage.getToastMessage("Successfully Deleted")).isVisible(visibleWait());
            deleted = true;
            adminPage.waitForLoaderToDisappear();

            adminPage.dismissToasts();
            adminPage.searchByUsername(username);
            assertThat(adminPage.getRecordsFoundLabel()).hasText("No Records Found", hasTextWait());
        } finally {
            if (!deleted) {
                deleteTempUserSafely(username);
            }
        }
    }

    @Test(priority = 8, description = "TC_ADMIN_008: User Management (Security): Logged-in primary Admin account cannot be deleted")
    public void selfDeletePrimaryAdminIsProtected() {
        adminPage.searchByUsername(DEFAULT_USERNAME);
        Locator adminRow = adminPage.getUserRowByUsername(DEFAULT_USERNAME);
        assertThat(adminRow).isVisible(visibleWait());

        Locator trashBtn = adminPage.getTrashButtonForRow(adminRow);
        if (trashBtn.count() > 0 && trashBtn.isVisible() && trashBtn.isEnabled()) {
            adminPage.dismissToasts();
            trashBtn.click();
            Locator cannotDeleteToast = adminPage.getToastMessage("Cannot be deleted");
            Locator dialog = adminPage.getDeleteDialog();
            cannotDeleteToast.or(dialog).first().waitFor(new Locator.WaitForOptions().setTimeout(DEFAULT_TIMEOUT_MS));
            if (dialog.isVisible()) {
                adminPage.clickConfirmDelete();
            }
            assertThat(cannotDeleteToast).isVisible(visibleWait());
        }

        adminPage.navigateDirectly();
        adminPage.searchByUsername(DEFAULT_USERNAME);
        assertThat(adminPage.getUserRowByUsername(DEFAULT_USERNAME)).isVisible(visibleWait());
    }

    // =========================================================================
    // 2. Job (Tests 9 - 11)
    // =========================================================================

    @Test(priority = 9, description = "TC_ADMIN_009: Job: Add, edit (after hydration), verify, and delete Job Title")
    public void manageJobTitleAddEditDelete() {
        String id = uniqueId();
        String jobTitle = "AutoJob_" + id;
        String jobTitleEdited = "AutoJobEdit_" + id;
        boolean deleted = false;
        try {
            adminPage.openTopbarDropdownOption("Job", "Job Titles");
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewJobTitleList"), urlWait());
            adminPage.clickAdd();
            adminPage.inputByExactLabel("Job Title").fill(jobTitle);
            adminPage.clickSave();
            assertThat(adminPage.getToastMessage("Successfully Saved")).isVisible(visibleWait());
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewJobTitleList"), urlWait());
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRowByExactName(jobTitle)).isVisible(visibleWait());

            adminPage.dismissToasts();
            adminPage.editRowByName(jobTitle);
            Locator editJobInput = adminPage.inputByExactLabel("Job Title");
            assertThat(editJobInput).hasValue(jobTitle, hasValueWait());
            editJobInput.fill(jobTitleEdited);
            adminPage.clickSave();
            assertThat(adminPage.getToastMessage("Successfully Updated")).isVisible(visibleWait());
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewJobTitleList"), urlWait());
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRowByExactName(jobTitleEdited)).isVisible(visibleWait());

            adminPage.dismissToasts();
            adminPage.deleteRowByName(jobTitleEdited);
            assertThat(adminPage.getToastMessage("Successfully Deleted")).isVisible(visibleWait());
            deleted = true;
            adminPage.waitForLoaderToDisappear();
        } finally {
            if (!deleted) {
                deleteRowByNameSafely(AdminPage.JOB_TITLES_PATH, jobTitleEdited);
                deleteRowByNameSafely(AdminPage.JOB_TITLES_PATH, jobTitle);
            }
        }
    }

    @Test(priority = 10, description = "TC_ADMIN_010: Job: Add Pay Grade, verify in Pay Grades list, and delete")
    public void managePayGradeAddAndDelete() {
        String payGrade = "AutoGrade_" + uniqueId();
        boolean deleted = false;
        try {
            adminPage.openTopbarDropdownOption("Job", "Pay Grades");
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewPayGrades"), urlWait());
            adminPage.clickAdd();
            adminPage.inputByExactLabel("Name").fill(payGrade);
            adminPage.clickSave();
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/payGrade/\\d+"), urlWait());

            adminPage.openTopbarDropdownOption("Job", "Pay Grades");
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewPayGrades"), urlWait());
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRowByExactName(payGrade)).isVisible(visibleWait());

            adminPage.dismissToasts();
            adminPage.deleteRowByName(payGrade);
            assertThat(adminPage.getToastMessage("Successfully Deleted")).isVisible(visibleWait());
            deleted = true;
            adminPage.waitForLoaderToDisappear();
        } finally {
            if (!deleted) {
                deleteRowByNameSafely(AdminPage.PAY_GRADES_PATH, payGrade);
            }
        }
    }

    @Test(priority = 11, description = "TC_ADMIN_011: Job: Add, edit (after hydration), verify, and delete Employment Status")
    public void manageEmploymentStatusAddEditDelete() {
        String id = uniqueId();
        String empStatus = "AutoStatus_" + id;
        String empStatusEdited = "AutoStatusEdit_" + id;
        boolean deleted = false;
        try {
            adminPage.openTopbarDropdownOption("Job", "Employment Status");
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/employmentStatus"), urlWait());
            adminPage.clickAdd();
            adminPage.inputByExactLabel("Name").fill(empStatus);
            adminPage.clickSave();
            assertThat(adminPage.getToastMessage("Successfully Saved")).isVisible(visibleWait());
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/employmentStatus"), urlWait());
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRowByExactName(empStatus)).isVisible(visibleWait());

            adminPage.dismissToasts();
            adminPage.editRowByName(empStatus);
            Locator editStatusInput = adminPage.inputByExactLabel("Name");
            assertThat(editStatusInput).hasValue(empStatus, hasValueWait());
            editStatusInput.fill(empStatusEdited);
            adminPage.clickSave();
            assertThat(adminPage.getToastMessage("Successfully Updated")).isVisible(visibleWait());
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/employmentStatus"), urlWait());
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRowByExactName(empStatusEdited)).isVisible(visibleWait());

            adminPage.dismissToasts();
            adminPage.deleteRowByName(empStatusEdited);
            assertThat(adminPage.getToastMessage("Successfully Deleted")).isVisible(visibleWait());
            deleted = true;
            adminPage.waitForLoaderToDisappear();
        } finally {
            if (!deleted) {
                deleteRowByNameSafely(AdminPage.EMPLOYMENT_STATUS_PATH, empStatusEdited);
                deleteRowByNameSafely(AdminPage.EMPLOYMENT_STATUS_PATH, empStatus);
            }
        }
    }

    // =========================================================================
    // 3. Organization (Tests 12 - 13)
    // =========================================================================

    @Test(priority = 12, description = "TC_ADMIN_012: Organization: General Information enforces mandatory Organization Name validation")
    public void organizationGeneralInfoValidation() {
        adminPage.openTopbarDropdownOption("Organization", "General Information");
        assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewOrganizationGeneralInformation"), urlWait());

        Locator orgNameInput = adminPage.inputByExactLabel("Organization Name");
        // Wait for GET /api/v2/admin/organization to populate before toggling Edit mode
        assertThat(orgNameInput).not().hasValue("", hasValueWait());

        adminPage.getEditSwitch().click();
        assertThat(orgNameInput).isEnabled(new LocatorAssertions.IsEnabledOptions().setTimeout(DEFAULT_TIMEOUT_MS));
        orgNameInput.click();
        orgNameInput.press("Control+a");
        orgNameInput.press("Backspace");
        orgNameInput.press("Tab");
        assertThat(orgNameInput).hasValue("", hasValueWait());

        adminPage.clickSave();
        assertThat(adminPage.getRequiredFieldErrors().first()).isVisible(visibleWait());
    }

    @Test(priority = 13, description = "TC_ADMIN_013: Organization: Locations mandatory validation, add, reload persistence, search, and delete")
    public void manageLocationsAddSearchAndDelete() {
        String locationName = "AutoLoc_" + uniqueId();
        boolean deleted = false;
        try {
            adminPage.openTopbarDropdownOption("Organization", "Locations");
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewLocations"), urlWait());

            adminPage.clickAdd();
            adminPage.clickSave();
            assertThat(adminPage.getRequiredFieldErrors().first()).isVisible(visibleWait());

            adminPage.inputByExactLabel("Name").fill(locationName);
            adminPage.selectDropdownOption(adminPage.selectByExactLabel("Country"), "United States");
            adminPage.clickSave();
            assertThat(adminPage.getToastMessage("Successfully Saved")).isVisible(visibleWait());
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewLocations"), urlWait());

            adminPage.dismissToasts();
            getPage().reload(new Page.ReloadOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRecordsFoundLabel()).isVisible(visibleWait());

            adminPage.inputByExactLabel("Name").fill(locationName);
            adminPage.clickSearch();
            assertThat(adminPage.getRowByExactName(locationName)).isVisible(visibleWait());

            adminPage.deleteRowByName(locationName);
            assertThat(adminPage.getToastMessage("Successfully Deleted")).isVisible(visibleWait());
            deleted = true;
            adminPage.waitForLoaderToDisappear();
        } finally {
            if (!deleted) {
                deleteRowByNameSafely(AdminPage.LOCATIONS_PATH, locationName);
            }
        }
    }

    // =========================================================================
    // 4. Qualifications (Tests 14 - 15)
    // =========================================================================

    @Test(priority = 14, description = "TC_ADMIN_014: Qualifications: Add Skill, reject duplicate name, and delete")
    public void manageSkillsAddDuplicateAndDelete() {
        String skillName = "AutoSkill_" + uniqueId();
        boolean deleted = false;
        try {
            adminPage.openTopbarDropdownOption("Qualifications", "Skills");
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewSkills"), urlWait());
            adminPage.clickAdd();
            adminPage.inputByExactLabel("Name").fill(skillName);
            adminPage.clickSave();
            assertThat(adminPage.getToastMessage("Successfully Saved")).isVisible(visibleWait());
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewSkills"), urlWait());
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRowByExactName(skillName)).isVisible(visibleWait());

            adminPage.dismissToasts();
            adminPage.clickAdd();
            adminPage.inputByExactLabel("Name").fill(skillName);
            assertThat(adminPage.getFieldErrorMessage("Already exists")).isVisible(visibleWait());
            adminPage.clickCancel();
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewSkills"), urlWait());
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRowByExactName(skillName)).isVisible(visibleWait());

            adminPage.dismissToasts();
            adminPage.deleteRowByName(skillName);
            assertThat(adminPage.getToastMessage("Successfully Deleted")).isVisible(visibleWait());
            deleted = true;
            adminPage.waitForLoaderToDisappear();
        } finally {
            if (!deleted) {
                deleteRowByNameSafely(AdminPage.SKILLS_PATH, skillName);
            }
        }
    }

    @Test(priority = 15, description = "TC_ADMIN_015: Qualifications: Add Education Level, reject duplicate, and delete")
    public void manageEducationAddDuplicateAndDelete() {
        String eduLevel = "AutoEdu_" + uniqueId();
        boolean deleted = false;
        try {
            adminPage.openTopbarDropdownOption("Qualifications", "Education");
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewEducation"), urlWait());
            adminPage.clickAdd();
            adminPage.inputByExactLabel("Level").fill(eduLevel);
            adminPage.clickSave();
            assertThat(adminPage.getToastMessage("Successfully Saved")).isVisible(visibleWait());
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewEducation"), urlWait());
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRowByExactName(eduLevel)).isVisible(visibleWait());

            adminPage.dismissToasts();
            adminPage.clickAdd();
            adminPage.inputByExactLabel("Level").fill(eduLevel);
            assertThat(adminPage.getFieldErrorMessage("Already exists")).isVisible(visibleWait());
            adminPage.clickCancel();
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/viewEducation"), urlWait());
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRowByExactName(eduLevel)).isVisible(visibleWait());

            adminPage.dismissToasts();
            adminPage.deleteRowByName(eduLevel);
            assertThat(adminPage.getToastMessage("Successfully Deleted")).isVisible(visibleWait());
            deleted = true;
            adminPage.waitForLoaderToDisappear();
        } finally {
            if (!deleted) {
                deleteRowByNameSafely(AdminPage.EDUCATION_PATH, eduLevel);
            }
        }
    }

    // =========================================================================
    // 5. Nationalities (Tests 16 - 17)
    // =========================================================================

    @Test(priority = 16, description = "TC_ADMIN_016: Nationalities: Add nationality, verify alphabetical order on page 1, and delete")
    public void manageNationalitiesAddSortAndDelete() {
        String natName = "AaaAutoNat_" + uniqueId();
        boolean deleted = false;
        try {
            adminPage.openTopbarLink("Nationalities");
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/nationality"), urlWait());
            assertThat(adminPage.getTableRows().first()).isVisible(visibleWait());

            adminPage.clickAdd();
            adminPage.inputByExactLabel("Name").fill(natName);
            adminPage.clickSave();
            assertThat(adminPage.getToastMessage("Successfully Saved")).isVisible(visibleWait());
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/nationality"), urlWait());
            adminPage.waitForLoaderToDisappear();
            assertThat(adminPage.getRowByExactName(natName)).isVisible(visibleWait());

            List<String> names = adminPage.getColumnValues(1);
            int createdIdx = names.indexOf(natName);
            Assert.assertTrue(createdIdx >= 0, "Expected newly added nationality '" + natName + "' on page 1");
            if (createdIdx + 1 < names.size()) {
                String nextName = names.get(createdIdx + 1);
                Assert.assertTrue(natName.compareToIgnoreCase(nextName) <= 0,
                        "Expected alphabetical order: '" + natName + "' before '" + nextName + "'");
            }
            if (createdIdx > 0) {
                String prevName = names.get(createdIdx - 1);
                Assert.assertTrue(prevName.compareToIgnoreCase(natName) <= 0,
                        "Expected alphabetical order: '" + prevName + "' before '" + natName + "'");
            }

            adminPage.dismissToasts();
            adminPage.deleteRowByName(natName);
            assertThat(adminPage.getToastMessage("Successfully Deleted")).isVisible(visibleWait());
            deleted = true;
            adminPage.waitForLoaderToDisappear();
        } finally {
            if (!deleted) {
                deleteRowByNameSafely(AdminPage.NATIONALITIES_PATH, natName);
            }
        }
    }

    @Test(priority = 17, description = "TC_ADMIN_017: Nationalities: Entering an existing nationality shows 'Already exists'")
    public void nationalityDuplicateShowsError() {
        adminPage.openTopbarLink("Nationalities");
        assertThat(getPage()).hasURL(Pattern.compile(".*/admin/nationality"), urlWait());
        assertThat(adminPage.getTableRows().first()).isVisible(visibleWait());

        String existingName = adminPage.getCellText(adminPage.getTableRows().first(), 1);
        Assert.assertFalse(existingName.isEmpty(), "Expected at least one existing nationality");

        adminPage.clickAdd();
        adminPage.inputByExactLabel("Name").fill(existingName);
        assertThat(adminPage.getFieldErrorMessage("Already exists")).isVisible(visibleWait());
        adminPage.clickCancel();
        assertThat(getPage()).hasURL(Pattern.compile(".*/admin/nationality"), urlWait());
    }

    // =========================================================================
    // 6. Corporate Branding (Test 18)
    // =========================================================================

    @Test(priority = 18, description = "TC_ADMIN_018: Corporate Branding: Controls render and oversized image (>1MB) is rejected")
    public void corporateBrandingControlsAndOversizedFileValidation() throws IOException {
        Path oversizedPng = Files.createTempFile("oversized_branding_", ".png");
        try {
            byte[] bigBytes = new byte[1_200_000];
            // Minimal PNG signature header so validation checks size limit
            bigBytes[0] = (byte) 0x89;
            bigBytes[1] = 0x50;
            bigBytes[2] = 0x4E;
            bigBytes[3] = 0x47;
            Files.write(oversizedPng, bigBytes);

            adminPage.openTopbarLink("Corporate Branding");
            assertThat(getPage()).hasURL(Pattern.compile(".*/admin/addTheme"), urlWait());
            assertThat(adminPage.getPageHeading("Corporate Branding")).isVisible(visibleWait());
            assertThat(adminPage.getButtonByName("Reset to Default")).isVisible(visibleWait());
            assertThat(adminPage.getButtonByName("Preview")).isVisible(visibleWait());
            assertThat(adminPage.getButtonByName("Publish")).isVisible(visibleWait());
            Assert.assertTrue(adminPage.getBrandingFileInputs().count() >= 3,
                    "Expected Client Logo, Client Banner, and Login Banner file inputs");

            Locator clientLogoInput = adminPage.getBrandingFileInputs().nth(0);
            adminPage.uploadFile(clientLogoInput, oversizedPng);
            try {
                adminPage.getFieldErrorMessage("Size").first().waitFor(new Locator.WaitForOptions().setTimeout(5000));
            } catch (Exception ignored) {
                adminPage.getButtonByName("Preview").click();
                adminPage.getFieldErrorMessage("Size").first().waitFor(new Locator.WaitForOptions().setTimeout(10000));
            }
            List<String> sizeErrors = adminPage.getAllFieldErrors().allInnerTexts();
            Assert.assertTrue(
                    sizeErrors.stream().anyMatch(e -> e.toLowerCase().matches(".*(size exceeded|too large|exceed).*")),
                    "Expected oversized file error, got: " + sizeErrors);
        } finally {
            Files.deleteIfExists(oversizedPng);
        }
    }
}
