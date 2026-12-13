package com.irctc.jyot;

import java.util.ArrayList;
import java.sql.*;
import com.irctc.aditya.DatabaseConnection;

public class ComplaintService {
    private final ArrayList<Complaint> complaints=new ArrayList<>();
    private int nextId = 1;
    public void add(String user,String pnr,String message,int rating) {
        if(message.trim().isEmpty() || rating<1 || rating>5) throw new IllegalArgumentException("Invalid feedback");
        if(DatabaseConnection.enabled()) {
            try(Connection c=DatabaseConnection.connect(); PreparedStatement st=c.prepareStatement("INSERT INTO complaint(username,pnr,message,rating) VALUES(?,?,?,?)")) {
                st.setString(1,user);
                st.setString(2,pnr);
                st.setString(3,message);
                st.setInt(4,rating);
                st.executeUpdate();
            } catch(SQLException e) {
                throw new IllegalArgumentException("Database: "+e.getMessage());
            }
        } else complaints.add(new Complaint(nextId++,user,pnr,message,rating));
    }

    public void show(String user) {
        if(DatabaseConnection.enabled()) {
            String sql="SELECT id,username,pnr,message,rating,response FROM complaint";
            if(user!=null) sql+=" WHERE username=?";
            try(Connection c=DatabaseConnection.connect(); PreparedStatement st=c.prepareStatement(sql)) {
                if(user!=null) st.setString(1,user);
                try(ResultSet rs=st.executeQuery()) {
                    while(rs.next()) {
                        Complaint complaint=new Complaint(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getInt(5));
                        complaint.response=rs.getString(6);
                        System.out.println(complaint);
                    }
                }
            } catch(SQLException e) {
                System.out.println("Database: "+e.getMessage());
            }
        } else for(Complaint c:complaints) if(user==null || c.user.equalsIgnoreCase(user)) System.out.println(c);
    }

    public void deleteResolved(int id) {
        if (DatabaseConnection.enabled()) {
            String sql = "DELETE FROM complaint WHERE id = ? AND response LIKE 'RESOLVED:%'";
            try (Connection connection = DatabaseConnection.connect();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, id);
                if (statement.executeUpdate() == 1) {
                    return;
                }
            } catch (SQLException e) {
                throw new IllegalArgumentException("Database: " + e.getMessage());
            }
        } else {
            java.util.Iterator<Complaint> iterator = complaints.iterator();
            while (iterator.hasNext()) {
                Complaint complaint = iterator.next();
                if (complaint.id == id && complaint.response.startsWith("RESOLVED:")) {
                    iterator.remove();
                    return;
                }
            }
        }
        throw new IllegalArgumentException("Resolved complaint not found.");
    }

    public void resolve(int id,String response) {
        if(response.trim().isEmpty()) throw new IllegalArgumentException("Response required");
        if(DatabaseConnection.enabled()) {
            try(Connection c=DatabaseConnection.connect(); PreparedStatement st=c.prepareStatement("UPDATE complaint SET response=? WHERE id=?")) {
                st.setString(1,"RESOLVED: "+response);
                st.setInt(2,id);
                if(st.executeUpdate()>0) return;
            } catch(SQLException e) {
                throw new IllegalArgumentException("Database: "+e.getMessage());
            }
        } else for(Complaint c:complaints) if(c.id==id) {
            c.response="RESOLVED: "+response;
            return;
        }
        throw new IllegalArgumentException("Complaint not found");
    }
}
