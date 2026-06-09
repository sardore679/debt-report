package uz.qarzdorlik.crm.service;

import java.util.List;
import uz.qarzdorlik.crm.domain.entity.Admin;
import uz.qarzdorlik.crm.domain.entity.AppUser;

public interface NotificationService {

    void notifyUser(AppUser user, String text);

    void notifyAdmins(List<Admin> admins, String text);

    void notifyAdmin(Admin admin, String text);
}
