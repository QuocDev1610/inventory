package inventory.model;

public class paging {
    private long totalRows;
    private final int recordPerPage;
    private int currentPage = 1;

    public paging(int recordPerPage) {
        this.recordPerPage = Math.max(1, recordPerPage);
    }

    public long getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(Long totalRows) {
        this.totalRows = (totalRows != null && totalRows > 0) ? totalRows : 0L;
        currentPage = Math.min(currentPage, Math.max(1, getTotalPages()));
    }

    public int getTotalPages() {
        return (int) Math.ceil((double) totalRows / recordPerPage);
    }

    public int getRecordPerPage() {
        return recordPerPage;
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public void setCurrentPage(int currentPage) {
        this.currentPage = Math.max(1, currentPage);
    }

    public int getPreviousPage() {
        return Math.max(1, currentPage - 1);
    }

    public int getNextPage() {
        return currentPage < getTotalPages() ? currentPage + 1 : Math.max(1, getTotalPages());
    }

    public int getOffset() {
        return (currentPage - 1) * recordPerPage;
    }

    public static final int MAX_VISIBLE_PAGES = 5;

    public int getWindowStart() {
        int total = getTotalPages();
        if (total <= 0) return 1;
        if (total <= MAX_VISIBLE_PAGES) return 1;
        int half = MAX_VISIBLE_PAGES / 2;
        int cur = Math.max(1, Math.min(total, currentPage));
        int start = cur - half;
        if (start < 1) start = 1;
        if (start + MAX_VISIBLE_PAGES - 1 > total) {
            start = Math.max(1, total - MAX_VISIBLE_PAGES + 1);
        }
        return start;
    }

    public int getWindowEnd() {
        int total = getTotalPages();
        if (total <= 0) return 0;
        if (total <= MAX_VISIBLE_PAGES) return total;
        return Math.min(total, getWindowStart() + MAX_VISIBLE_PAGES - 1);
    }

    public java.util.List<Integer> getVisiblePages() {
        java.util.List<Integer> pages = new java.util.ArrayList<>();
        int start = getWindowStart();
        int end = getWindowEnd();
        for (int i = start; i <= end; i++) {
            pages.add(i);
        }
        return pages;
    }

    public boolean isHasPrevJump() {
        return getWindowStart() > 1;
    }

    public boolean isHasNextJump() {
        int total = getTotalPages();
        return total > 0 && getWindowEnd() < total;
    }
}
